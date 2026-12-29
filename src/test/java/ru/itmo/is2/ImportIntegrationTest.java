package ru.itmo.is2;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ru.itmo.is2.exception.BadRequestException;
import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.model.Role;
import ru.itmo.is2.repository.AppUserRepository;
import ru.itmo.is2.service.RouteService;

@SpringBootTest
@AutoConfigureMockMvc
class ImportIntegrationTest extends EmbeddedDatabaseTest {
    @Autowired
    MockMvc anonymous;

    @Autowired
    WebApplicationContext context;

    @Autowired
    ObjectMapper om;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    AppUserRepository userRepository;

    @SpyBean
    RouteService routeService;

    MockMvc mvc;

    String username;

    String tag;

    @BeforeEach
    void authenticate() throws Exception {
        username = randomName();
        mvc = clientFor(username);
        tag = UUID.randomUUID().toString().substring(0, 8);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM is2_route");
        jdbc.update("DELETE FROM is2_location");
        jdbc.update("DELETE FROM is2_coordinates");
    }

    @Test
    void jsonImportCreatesRoutesWithNestedObjects() throws Exception {
        upload("routes.json", """
                [
                  {"name":"%1$s one","coordinates":{"x":1,"y":2},
                   "from":{"x":3,"y":4.5,"name":"%1$s start"},"to":{"x":5,"y":6,"name":"%1$s end"},
                   "distance":100,"rating":4.5},
                  {"name":"%1$s two","coordinates":{"x":7,"y":8},"to":null,"distance":2}
                ]""".formatted(tag))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.objectsCount").value(2))
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.format").value("JSON"))
                .andExpect(jsonPath("$.fileName").value("routes.json"));

        mvc.perform(get("/api/routes").param("name", tag).param("sort", "name,asc"))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].from.name").value(tag + " start"))
                .andExpect(jsonPath("$.content[0].to.name").value(tag + " end"))
                .andExpect(jsonPath("$.content[0].ownerUsername").value(username))
                .andExpect(jsonPath("$.content[1].from").doesNotExist())
                .andExpect(jsonPath("$.content[1].to").doesNotExist());
    }

    @Test
    void yamlAndCsvImportsCreateRoutes() throws Exception {
        upload("routes.yml", """
                - name: %1$s yaml
                  coordinates: {x: 1, y: 2}
                  from: {x: 3, y: 4.5, name: Start}
                  distance: 10
                  rating: 2.5
                """.formatted(tag))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.format").value("YAML"))
                .andExpect(jsonPath("$.objectsCount").value(1));

        upload("routes.csv", """
                name,coordinates.x,coordinates.y,from.x,from.y,from.name,to.x,to.y,to.name,distance,rating
                %1$s csv one,1,2,3,4.5,"Start, north",,,,10,
                %1$s csv two,5,6,,,,7,8,,20,1.5
                """.formatted(tag))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.format").value("CSV"))
                .andExpect(jsonPath("$.objectsCount").value(2));

        upload("excel.csv", "﻿name;distance;rating;coordinates.x;coordinates.y;from.x;from.y;from.name;to.x;to.y;to.name\n"
                + tag + " excel;12;3,5;1;2;;;;;;\n")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.objectsCount").value(1));

        mvc.perform(get("/api/routes").param("name", tag).param("sort", "name,asc"))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[0].from.name").value("Start, north"))
                .andExpect(jsonPath("$.content[0].to").doesNotExist())
                .andExpect(jsonPath("$.content[0].rating").doesNotExist())
                .andExpect(jsonPath("$.content[1].from").doesNotExist())
                .andExpect(jsonPath("$.content[1].to.name").doesNotExist())
                .andExpect(jsonPath("$.content[2].rating").value(3.5));
    }

    @Test
    void invalidRecordCancelsWholeImport() throws Exception {
        JsonNode error = json(upload("routes.json", """
                [
                  {"name":"%1$s ok","coordinates":{"x":1,"y":2},"from":{"x":1,"y":1,"name":"%1$s place"},"distance":5},
                  {"name":"%1$s ok too","coordinates":{"x":1,"y":2},"distance":5},
                  {"name":"","coordinates":{"x":1},"from":{"x":1,"y":1,"name":"  "},"distance":1,"rating":-1}
                ]""".formatted(tag))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("IMPORT_FAILED")));
        assert error.get("message").asText().startsWith("Import #");
        JsonNode fields = error.get("fieldErrors");
        assert fields.has("record 3.name") : fields;
        assert fields.has("record 3.coordinates.y") : fields;
        assert fields.has("record 3.from.name") : fields;
        assert fields.has("record 3.distance") : fields;
        assert fields.has("record 3.rating") : fields;
        assert !fields.has("record 1.name") : fields;

        assertNothingImported();
        mvc.perform(get("/api/imports"))
                .andExpect(jsonPath("$.content[0].status").value("FAILED"))
                .andExpect(jsonPath("$.content[0].objectsCount").doesNotExist())
                .andExpect(jsonPath("$.content[0].finishedAt").exists());
        String reason = json(mvc.perform(get("/api/imports"))).get("content").get(0).get("errorMessage").asText();
        assert reason.contains("record 3.distance") : reason;
    }

    @Test
    void failureInTheMiddleRollsBackCreatedObjects() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        doAnswer(invocation -> {
            if (calls.incrementAndGet() == 3) {
                throw new BadRequestException("simulated failure");
            }
            return invocation.callRealMethod();
        }).when(routeService).create(any());

        upload("routes.json", """
                [
                  {"name":"%1$s a","coordinates":{"x":1,"y":2},"from":{"x":1,"y":1,"name":"%1$s place a"},"distance":5},
                  {"name":"%1$s b","coordinates":{"x":3,"y":4},"from":{"x":2,"y":2,"name":"%1$s place b"},"distance":5},
                  {"name":"%1$s c","coordinates":{"x":5,"y":6},"distance":5}
                ]""".formatted(tag))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("IMPORT_FAILED"))
                .andExpect(jsonPath("$.fieldErrors['record 3']").value("simulated failure"));

        assert calls.get() == 3;
        assertNothingImported();
        Integer coordinates = jdbc.queryForObject(
                "SELECT count(*) FROM is2_coordinates c JOIN is2_app_user u ON u.id = c.owner_id WHERE u.username = ?",
                Integer.class, username);
        assert coordinates == 0 : coordinates;
        mvc.perform(get("/api/imports")).andExpect(jsonPath("$.content[0].status").value("FAILED"));
    }

    @Test
    void malformedFilesAreReported() throws Exception {
        upload("routes.json", "[{\"name\": \"x\",")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("not valid JSON")));
        upload("routes.json", "{\"name\":\"x\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("list of routes")));
        upload("routes.json", "[]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("no records")));
        upload("routes.json", """
                [{"name":"a","coordinates":{"x":1,"y":2},"distance":"far"},
                 {"name":"b","coordinates":{"x":1,"y":2},"distance":5,"speed":3},
                 {"name":"c","coordinates":{"x":1.5,"y":2},"distance":5},
                 7]""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['record 1.distance']").value("expected an integer"))
                .andExpect(jsonPath("$.fieldErrors['record 2.speed']").value("unknown field"))
                .andExpect(jsonPath("$.fieldErrors['record 3.coordinates.x']").value("expected an integer"))
                .andExpect(jsonPath("$.fieldErrors['record 4']").exists());
        upload("routes.yaml", "- name: a\n  coordinates: [1, 2\n")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("not valid YAML")));
        upload("routes.csv", "name,distance\nx,5\n")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("missing: coordinates.x")));
        upload("routes.csv", """
                name,coordinates.x,coordinates.y,from.x,from.y,from.name,to.x,to.y,to.name,distance,rating
                a,1,2,,,,,,,ten,
                b,1,2,,,,,,,5
                c,1,,1,,,,,,5,
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['record 1.distance']").exists())
                .andExpect(jsonPath("$.fieldErrors['record 2']").value("expected 11 values, got 10"))
                .andExpect(jsonPath("$.fieldErrors['record 3.coordinates.y']").value("y is required"))
                .andExpect(jsonPath("$.fieldErrors['record 3.from.y']").value("y is required"));
        upload("routes.json", "[{\"name\":\"" + "n".repeat(300) + "\",\"coordinates\":{\"x\":1,\"y\":2},\"distance\":5}]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['record 1.name']").value("name must be at most 255 characters"));
        assertNothingImported();
    }

    @Test
    void unsupportedFilesAreRejectedWithoutHistory() throws Exception {
        long before = json(mvc.perform(get("/api/imports"))).get("totalElements").asLong();
        upload("routes.txt", "anything")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        upload("routes.json", "")
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/imports")).andExpect(status().isBadRequest());
        anonymous.perform(multipart("/api/imports").file(file("routes.json", "[]")))
                .andExpect(status().isUnauthorized());
        assert json(mvc.perform(get("/api/imports"))).get("totalElements").asLong() == before;
    }

    @Test
    void usersSeeOwnImportsAndAdminsSeeAll() throws Exception {
        String record = "[{\"name\":\"%s\",\"coordinates\":{\"x\":1,\"y\":2},\"distance\":5}]";
        int mine = json(upload("mine.json", record.formatted(tag + " mine")).andExpect(status().isCreated()))
                .get("id").asInt();

        String otherName = randomName();
        MockMvc other = clientFor(otherName);
        int theirs = json(other.perform(multipart("/api/imports")
                        .file(file("theirs.json", record.formatted(tag + " theirs"))))
                .andExpect(status().isCreated())).get("id").asInt();

        JsonNode own = json(mvc.perform(get("/api/imports").param("size", "100")));
        own.get("content").forEach(item -> {
            assert username.equals(item.get("username").asText()) : item;
        });
        assert contains(own, mine) && !contains(own, theirs);

        String adminName = randomName();
        MockMvc admin = clientFor(adminName);
        AppUser user = userRepository.findByUsername(adminName).orElseThrow();
        user.setRole(Role.ADMIN);
        userRepository.saveAndFlush(user);
        JsonNode all = json(admin.perform(get("/api/imports").param("size", "100")));
        assert contains(all, mine) && contains(all, theirs);
        assert all.get("content").get(0).get("id").asInt() > all.get("content").get(1).get("id").asInt();

        mvc.perform(get("/api/imports").param("size", "1000")).andExpect(status().isBadRequest());
    }

    @Test
    void duplicateNamesAreRejectedInsideOneFileAndAgainstExistingData() throws Exception {
        upload("routes.json", """
                [
                  {"name":"%1$s same","coordinates":{"x":1,"y":2},"distance":5},
                  {"name":"%1$s SAME","coordinates":{"x":3,"y":4},"distance":6}
                ]""".formatted(tag))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['record 2']")
                        .value("Route with name '%s SAME' already exists".formatted(tag)));
        upload("routes.json", """
                [
                  {"name":"%1$s a","coordinates":{"x":1,"y":2},"from":{"x":1,"y":1,"name":"%1$s place"},"distance":5},
                  {"name":"%1$s b","coordinates":{"x":3,"y":4},"to":{"x":2,"y":2,"name":"%1$s Place"},"distance":6}
                ]""".formatted(tag))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['record 2']")
                        .value("Location with name '%s Place' already exists".formatted(tag)));
        assertNothingImported();

        mvc.perform(post("/api/routes").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"%s taken","coordinates":{"x":1,"y":2},"distance":5}""".formatted(tag)))
                .andExpect(status().isCreated());
        upload("routes.yaml", """
                - name: %1$s free
                  coordinates: {x: 1, y: 2}
                  distance: 5
                - name: %1$s Taken
                  coordinates: {x: 1, y: 2}
                  distance: 5
                """.formatted(tag))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['record 2']").exists());
        mvc.perform(get("/api/routes").param("name", tag)).andExpect(jsonPath("$.totalElements").value(1));
    }

    private void assertNothingImported() throws Exception {
        mvc.perform(get("/api/routes").param("name", tag)).andExpect(jsonPath("$.totalElements").value(0));
        Integer locations = jdbc.queryForObject("SELECT count(*) FROM is2_location WHERE name LIKE ?", Integer.class,
                tag + "%");
        assert locations == 0 : locations;
    }

    private static boolean contains(JsonNode page, int id) {
        for (JsonNode item : page.get("content")) {
            if (item.get("id").asInt() == id) {
                return true;
            }
        }
        return false;
    }

    private ResultActions upload(String fileName, String content) throws Exception {
        return mvc.perform(multipart("/api/imports").file(file(fileName, content)));
    }

    private static MockMultipartFile file(String fileName, String content) {
        return new MockMultipartFile("file", fileName, MediaType.APPLICATION_OCTET_STREAM_VALUE,
                content.getBytes(StandardCharsets.UTF_8));
    }

    private JsonNode json(ResultActions actions) throws Exception {
        return om.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    private static String randomName() {
        return "imp_" + UUID.randomUUID().toString().substring(0, 8);
    }

    private MockMvc clientFor(String name) throws Exception {
        String body = anonymous.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"secret123\"}".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String token = om.readTree(body).get("accessToken").asText();
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultRequest(get("/").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .build();
    }
}
