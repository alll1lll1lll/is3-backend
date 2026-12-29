package ru.itmo.is2;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.model.Role;
import ru.itmo.is2.repository.AppUserRepository;
import ru.itmo.is2.security.refresh.RefreshTokenCookie;
import ru.itmo.is2.security.user.AdminBootstrap;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.admin.usernames=boot_admin, not_registered_admin")
@AutoConfigureMockMvc
class ApiIntegrationTest extends EmbeddedDatabaseTest {
    @Autowired
    MockMvc anonymous;

    @Autowired
    WebApplicationContext context;

    @Autowired
    ObjectMapper om;

    @Autowired
    AppUserRepository userRepository;

    @Autowired
    AdminBootstrap adminBootstrap;

    MockMvc mvc;

    String username;

    @BeforeEach
    void authenticate() throws Exception {
        username = randomUsername();
        mvc = clientFor(username);
    }

    private static String randomUsername() {
        return "user_" + UUID.randomUUID().toString().substring(0, 8);
    }

    private MockMvc clientFor(String name) throws Exception {
        String token = register(name, "secret123").get("accessToken").asText();
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultRequest(get("/").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .build();
    }

    private JsonNode register(String username, String password) throws Exception {
        return anonymousPost("/api/auth/register", credentials(username, password), 201);
    }

    private JsonNode anonymousPost(String url, String body, int expectedStatus) throws Exception {
        String res = anonymous.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return om.readTree(res);
    }

    private static String credentials(String username, String password) {
        return "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password);
    }

    @Test
    void authentication() throws Exception {
        anonymous.perform(get("/api/routes"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
        anonymous.perform(get("/api/routes").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.token"))
                .andExpect(status().isUnauthorized());

        register("alice", "password1");
        JsonNode taken = anonymousPost("/api/auth/register", credentials("alice", "password2"), 409);
        assert "USERNAME_TAKEN".equals(taken.get("error").asText());

        JsonNode invalid = anonymousPost("/api/auth/register", credentials("b", "123"), 400);
        assert invalid.get("fieldErrors").has("username");
        assert invalid.get("fieldErrors").has("password");

        JsonNode wrong = anonymousPost("/api/auth/login", credentials("alice", "wrong-pass"), 401);
        assert "INVALID_CREDENTIALS".equals(wrong.get("error").asText());
        anonymousPost("/api/auth/login", credentials("nobody", "whatever"), 401);

        MockHttpServletResponse loginResponse = anonymousPostResponse("/api/auth/login",
                credentials("alice", "password1"), 200);
        JsonNode login = om.readTree(loginResponse.getContentAsString());
        assert !login.has("refreshToken");
        assert login.hasNonNull("accessTokenExpiresAt");
        String setCookie = loginResponse.getHeader(HttpHeaders.SET_COOKIE);
        assert setCookie.contains("HttpOnly");
        assert setCookie.contains("SameSite=Strict");
        assert setCookie.contains("Path=/api/auth");
        anonymous.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + login.get("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"));
        anonymous.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshCookie(loginResponse).getValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenRotationAndReuseDetection() throws Exception {
        Cookie first = refreshCookie(anonymousPostResponse("/api/auth/register", credentials("bob", "password1"), 201));

        MockHttpServletResponse rotatedResponse = refresh(first, 200);
        Cookie second = refreshCookie(rotatedResponse);
        assert !second.getValue().equals(first.getValue());
        JsonNode rotated = om.readTree(rotatedResponse.getContentAsString());
        assert "bob".equals(rotated.get("username").asText());
        anonymous.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + rotated.get("accessToken").asText()))
                .andExpect(status().isOk());

        JsonNode reused = om.readTree(refresh(first, 401).getContentAsString());
        assert "INVALID_REFRESH_TOKEN".equals(reused.get("error").asText());
        refresh(second, 401);

        Cookie third = refreshCookie(anonymousPostResponse("/api/auth/login", credentials("bob", "password1"), 200));
        MockHttpServletResponse logout = anonymous.perform(post("/api/auth/logout").cookie(third))
                .andExpect(status().isNoContent())
                .andReturn().getResponse();
        assert refreshCookie(logout).getMaxAge() == 0;
        refresh(third, 401);

        refresh(new Cookie(RefreshTokenCookie.NAME, "garbage"), 401);
        anonymous.perform(post("/api/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("INVALID_REFRESH_TOKEN"));
        anonymous.perform(post("/api/auth/logout")).andExpect(status().isNoContent());
    }

    private MockHttpServletResponse anonymousPostResponse(String url, String body, int expectedStatus)
            throws Exception {
        return anonymous.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse refresh(Cookie cookie, int expectedStatus) throws Exception {
        return anonymous.perform(post("/api/auth/refresh").cookie(cookie))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse();
    }

    private static Cookie refreshCookie(MockHttpServletResponse response) {
        Cookie cookie = response.getCookie(RefreshTokenCookie.NAME);
        assert cookie != null && cookie.isHttpOnly();
        return cookie;
    }

    private JsonNode postJson(String url, String body, int expectedStatus) throws Exception {
        String res = mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return om.readTree(res);
    }

    @Test
    void fullFlow() throws Exception {
        int a = postJson("/api/locations", "{\"x\":1,\"y\":1.5,\"name\":\"Alpha\"}", 201).get("id").asInt();
        int b = postJson("/api/locations", "{\"x\":10,\"y\":2,\"name\":\"Beta\"}", 201).get("id").asInt();

        postJson("/api/locations", "{\"x\":1,\"y\":1,\"name\":\"  \"}", 400);

        JsonNode r1 = postJson("/api/routes", """
                {"name":"Route one","coordinates":{"x":5,"y":6},"from":{"id":%d},"to":{"id":%d},
                 "distance":100,"rating":4.5}""".formatted(a, b), 201);
        int r1Id = r1.get("id").asInt();
        int coordId = r1.get("coordinates").get("id").asInt();

        postJson("/api/routes", """
                {"name":"Second road","coordinates":{"id":%d},"from":{"id":%d},"to":{"id":%d},
                 "distance":50,"rating":4.5}""".formatted(coordId, a, b), 201);
        postJson("/api/routes", """
                {"name":"Third","coordinates":{"x":0,"y":0},"from":{"x":99,"y":0,"name":"Gamma"},
                 "distance":7}""", 201);

        JsonNode err = postJson("/api/routes", """
                {"name":"","coordinates":{"x":1,"y":1},"distance":1,"rating":-1}""", 400);
        assert err.get("fieldErrors").has("name");
        assert err.get("fieldErrors").has("distance");
        assert err.get("fieldErrors").has("rating");

        mvc.perform(get("/api/routes/" + r1Id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from.name").value("Alpha"))
                .andExpect(jsonPath("$.creationDate").exists());

        mvc.perform(get("/api/routes?page=0&size=2&sort=name,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].name").value("Third"));
        mvc.perform(get("/api/routes?fromName=alp"))
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/routes?sort=to.name,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(get("/api/routes?sort=bogus,asc")).andExpect(status().isBadRequest());

        mvc.perform(put("/api/routes/" + r1Id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Route one upd","coordinates":{"id":%d},"from":{"id":%d},"to":null,
                         "distance":120,"rating":null,"version":1}""".formatted(coordId, b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Route one upd"))
                .andExpect(jsonPath("$.to").doesNotExist())
                .andExpect(jsonPath("$.version").value(2));

        mvc.perform(get("/api/special/max-from"))
                .andExpect(jsonPath("$.from.name").value("Gamma"));
        mvc.perform(get("/api/special/count-by-rating?rating=4.5"))
                .andExpect(jsonPath("$.count").value(1));
        mvc.perform(get("/api/special/name-contains?substring=Route"))
                .andExpect(jsonPath("$", hasSize(1)));
        postJson("/api/special/between", """
                {"fromId":%d,"toId":%d,"name":"Long way","coordinates":{"x":1,"y":2},"distance":900}"""
                .formatted(a, b), 201);
        mvc.perform(get("/api/special/between?fromId=%d&toId=%d&mode=SHORTEST".formatted(a, b)))
                .andExpect(jsonPath("$.distance").value(50));
        mvc.perform(get("/api/special/between?fromId=%d&toId=%d&mode=LONGEST".formatted(a, b)))
                .andExpect(jsonPath("$.distance").value(900));

        mvc.perform(delete("/api/locations/" + a).param("version", "1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("RESOURCE_IN_USE"));
        mvc.perform(delete("/api/coordinates/" + coordId).param("version", "1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("RESOURCE_IN_USE"));

        mvc.perform(delete("/api/routes/" + r1Id).param("version", "2")).andExpect(status().isNoContent());
        mvc.perform(get("/api/routes/" + r1Id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/routes/" + r1Id))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void errorResponses() throws Exception {
        JsonNode wrongType = postJson("/api/routes", """
                {"name":"x","coordinates":{"x":1,"y":1},"distance":"far"}""", 400);
        assert "VALIDATION_FAILED".equals(wrongType.get("error").asText());
        assert wrongType.get("fieldErrors").has("distance");

        JsonNode malformed = postJson("/api/routes", "{not json", 400);
        assert "MALFORMED_REQUEST".equals(malformed.get("error").asText());

        JsonNode badRef = postJson("/api/routes", """
                {"name":"x","coordinates":{"x":1},"distance":5}""", 400);
        assert badRef.get("fieldErrors").has("coordinates");

        mvc.perform(get("/api/special/count-by-rating?rating=-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.rating").exists());
        mvc.perform(get("/api/special/count-by-rating"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.rating").value("required parameter"));
        mvc.perform(get("/api/special/between?fromId=1&toId=2&mode=WRONG"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.mode").exists());
        mvc.perform(get("/api/special/between?fromId=999999&toId=999998"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/routes?sort=bogus,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        mvc.perform(patch("/api/routes/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void onlyOwnerCanModify() throws Exception {
        String otherName = randomUsername();
        MockMvc other = clientFor(otherName);

        JsonNode route = postJson("/api/routes", """
                {"name":"Owned","coordinates":{"x":1,"y":2},"from":{"x":3,"y":4,"name":"Mine"},
                 "distance":10}""", 201);
        int routeId = route.get("id").asInt();
        int coordinatesId = route.get("coordinates").get("id").asInt();
        int locationId = route.get("from").get("id").asInt();
        assert username.equals(route.get("ownerUsername").asText());
        assert username.equals(route.get("coordinates").get("ownerUsername").asText());
        assert username.equals(route.get("from").get("ownerUsername").asText());

        other.perform(get("/api/routes/" + routeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerUsername").value(username));
        other.perform(put("/api/routes/" + routeId).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Stolen","coordinates":{"id":%d},"distance":10,"version":1}"""
                        .formatted(coordinatesId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));
        other.perform(delete("/api/routes/" + routeId).param("version", "1")).andExpect(status().isForbidden());
        other.perform(delete("/api/locations/" + locationId).param("version", "1"))
                .andExpect(status().isForbidden());
        other.perform(put("/api/coordinates/" + coordinatesId).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"x\":0,\"y\":0,\"version\":1}"))
                .andExpect(status().isForbidden());

        String linked = other.perform(post("/api/routes").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Linked","coordinates":{"id":%d},"from":{"id":%d},"distance":5}"""
                        .formatted(coordinatesId, locationId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerUsername").value(otherName))
                .andExpect(jsonPath("$.from.ownerUsername").value(username))
                .andReturn().getResponse().getContentAsString();
        other.perform(delete("/api/routes/" + om.readTree(linked).get("id").asInt()).param("version", "1"))
                .andExpect(status().isNoContent());

        mvc.perform(delete("/api/routes/" + routeId).param("version", "1")).andExpect(status().isNoContent());
        mvc.perform(delete("/api/locations/" + locationId).param("version", "1"))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/coordinates/" + coordinatesId).param("version", "1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void staleVersionIsRejected() throws Exception {
        JsonNode route = postJson("/api/routes", """
                {"name":"Shared","coordinates":{"x":1,"y":2},"distance":10}""", 201);
        int id = route.get("id").asInt();
        int coordinatesId = route.get("coordinates").get("id").asInt();
        assert route.get("version").asInt() == 1;

        putRoute(id, coordinatesId, "First edit", 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
        putRoute(id, coordinatesId, "Lost update", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("VERSION_CONFLICT"));
        mvc.perform(put("/api/routes/" + id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"No version","coordinates":{"id":%d},"distance":10}""".formatted(coordinatesId)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/routes/" + id)).andExpect(jsonPath("$.name").value("First edit"));

        mvc.perform(delete("/api/routes/" + id)).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/routes/" + id).param("version", "1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("VERSION_CONFLICT"));
        mvc.perform(delete("/api/routes/" + id).param("version", "2")).andExpect(status().isNoContent());
        mvc.perform(delete("/api/routes/" + id).param("version", "2")).andExpect(status().isNotFound());
    }

    @Test
    void concurrentUpdatesOfSameVersionLetOnlyOneWin() throws Exception {
        JsonNode route = postJson("/api/routes", """
                {"name":"Race","coordinates":{"x":1,"y":2},"distance":10}""", 201);
        int id = route.get("id").asInt();
        int coordinatesId = route.get("coordinates").get("id").asInt();

        int writers = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(writers);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < writers; i++) {
                String name = "Writer " + i;
                Callable<Integer> task = () -> {
                    start.await();
                    return putRoute(id, coordinatesId, name, 1).andReturn().getResponse().getStatus();
                };
                results.add(pool.submit(task));
            }
            start.countDown();
            int ok = 0;
            int conflict = 0;
            for (Future<Integer> result : results) {
                int code = result.get();
                if (code == 200) {
                    ok++;
                } else if (code == 409) {
                    conflict++;
                }
            }
            assert ok == 1 : "expected exactly one successful update, got " + ok;
            assert conflict == writers - 1 : "expected " + (writers - 1) + " conflicts, got " + conflict;
        } finally {
            pool.shutdownNow();
        }
        mvc.perform(get("/api/routes/" + id)).andExpect(jsonPath("$.version").value(2));
        mvc.perform(delete("/api/routes/" + id).param("version", "2")).andExpect(status().isNoContent());
    }

    private ResultActions putRoute(int id, int coordinatesId, String name, int version) throws Exception {
        return mvc.perform(put("/api/routes/" + id).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"%s","coordinates":{"id":%d},"distance":10,"version":%d}"""
                .formatted(name, coordinatesId, version)));
    }

    @Test
    void adminCanModifyAnyObjectAndManageRoles() throws Exception {
        JsonNode route = postJson("/api/routes", """
                {"name":"Users route","coordinates":{"x":1,"y":2},"from":{"x":3,"y":4,"name":"Users place"},
                 "distance":10}""", 201);
        int routeId = route.get("id").asInt();
        int coordinatesId = route.get("coordinates").get("id").asInt();
        int locationId = route.get("from").get("id").asInt();

        mvc.perform(get("/api/auth/me")).andExpect(jsonPath("$.role").value("USER"));
        mvc.perform(get("/api/users")).andExpect(status().isForbidden());

        String adminName = randomUsername();
        MockMvc admin = clientFor(adminName);
        setRole(adminName, Role.ADMIN);
        admin.perform(get("/api/auth/me")).andExpect(jsonPath("$.role").value("ADMIN"));

        admin.perform(put("/api/routes/" + routeId).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Fixed by admin","coordinates":{"id":%d},"distance":10,"version":1}"""
                        .formatted(coordinatesId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Fixed by admin"))
                .andExpect(jsonPath("$.ownerUsername").value(username));

        String otherName = randomUsername();
        MockMvc other = clientFor(otherName);
        other.perform(delete("/api/locations/" + locationId).param("version", "1")).andExpect(status().isForbidden());

        admin.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.username == '%s')].role".formatted(adminName)).value("ADMIN"));
        admin.perform(put("/api/users/" + otherName + "/role").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
        admin.perform(put("/api/users/" + otherName + "/role").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"OWNER\"}"))
                .andExpect(status().isBadRequest());
        admin.perform(put("/api/users/" + adminName + "/role").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"USER\"}"))
                .andExpect(status().isBadRequest());
        admin.perform(put("/api/users/nobody_here/role").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isNotFound());

        other.perform(delete("/api/routes/" + routeId).param("version", "2")).andExpect(status().isNoContent());
        other.perform(delete("/api/locations/" + locationId).param("version", "1")).andExpect(status().isNoContent());
        admin.perform(delete("/api/coordinates/" + coordinatesId).param("version", "1"))
                .andExpect(status().isNoContent());

        admin.perform(put("/api/users/" + otherName + "/role").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"USER\"}"))
                .andExpect(status().isOk());
        other.perform(get("/api/users")).andExpect(status().isForbidden());
    }

    @Test
    void configuredAdministratorsArePromotedOnStartup() throws Exception {
        JsonNode registered = register("boot_admin", "secret123");
        assert "USER".equals(registered.get("role").asText());

        adminBootstrap.run(null);

        JsonNode login = anonymousPost("/api/auth/login", credentials("boot_admin", "secret123"), 200);
        assert "ADMIN".equals(login.get("role").asText());
    }

    private void setRole(String name, Role role) {
        AppUser user = userRepository.findByUsername(name).orElseThrow();
        user.setRole(role);
        userRepository.saveAndFlush(user);
    }
}
