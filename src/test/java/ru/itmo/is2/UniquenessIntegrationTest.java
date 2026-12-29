package ru.itmo.is2;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ru.itmo.is2.transaction.SerializableTransaction;

@SpringBootTest
@AutoConfigureMockMvc
class UniquenessIntegrationTest extends EmbeddedDatabaseTest {
    private static final int WRITERS = 8;

    @Autowired
    MockMvc anonymous;

    @Autowired
    WebApplicationContext context;

    @Autowired
    ObjectMapper om;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    IsolationProbe probe;

    MockMvc mvc;

    String tag;

    @TestConfiguration
    static class ProbeConfig {
        @Bean
        IsolationProbe isolationProbe() {
            return new IsolationProbe();
        }
    }

    static class IsolationProbe {
        @PersistenceContext
        EntityManager entityManager;

        @SerializableTransaction
        public String serializable() {
            return current();
        }

        @Transactional
        public String byDefault() {
            return current();
        }

        private String current() {
            return (String) entityManager.createNativeQuery("SHOW transaction_isolation").getSingleResult();
        }
    }

    @BeforeEach
    void authenticate() throws Exception {
        tag = UUID.randomUUID().toString().substring(0, 8);
        mvc = clientFor("user_" + tag);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM is2_route");
        jdbc.update("DELETE FROM is2_location");
        jdbc.update("DELETE FROM is2_coordinates");
    }

    @Test
    void serializableTransactionsReallyRunWithSerializableIsolation() {
        assert "serializable".equals(probe.serializable()) : probe.serializable();
        assert "read committed".equals(probe.byDefault()) : probe.byDefault();
        assert "serializable".equals(probe.serializable());
    }

    @Test
    void routeAndLocationNamesAreUniqueIgnoringCase() throws Exception {
        JsonNode route = create("/api/routes", route(tag + " Route", tag + " Place"), 201);
        int routeId = route.get("id").asInt();
        int coordinatesId = route.get("coordinates").get("id").asInt();
        int locationId = route.get("from").get("id").asInt();

        expectConflict(post("/api/routes"), route(tag + " ROUTE", null),
                "Route with name '" + tag + " ROUTE' already exists");
        expectConflict(post("/api/routes"), route(tag + " other", tag + " place"),
                "Location with name '" + tag + " place' already exists");
        expectConflict(post("/api/locations"), location(tag + " PLACE", null),
                "Location with name '" + tag + " PLACE' already exists");

        create("/api/locations", location(null, null), 201);
        create("/api/locations", location(null, null), 201);

        JsonNode second = create("/api/routes", route(tag + " second", null), 201);
        expectConflict(put("/api/routes/" + second.get("id").asInt()), """
                {"name":"%s route","coordinates":{"id":%d},"distance":5,"version":1}"""
                .formatted(tag, second.get("coordinates").get("id").asInt()),
                "Route with name '" + tag + " route' already exists");

        mvc.perform(put("/api/routes/" + routeId).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"%s route","coordinates":{"id":%d},"distance":7,"version":1}"""
                        .formatted(tag, coordinatesId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(tag + " route"));
        mvc.perform(put("/api/locations/" + locationId).contentType(MediaType.APPLICATION_JSON)
                        .content(location(tag + " Place", 1)))
                .andExpect(status().isOk());

        mvc.perform(post("/api/special/between").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"%s ROUTE","coordinates":{"x":1,"y":1},"fromId":%d,"toId":%d,"distance":3}"""
                        .formatted(tag, locationId, locationId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("UNIQUENESS_VIOLATION"));
    }

    @Test
    void concurrentCreationOfRoutesWithSameNameCreatesExactlyOne() throws Exception {
        List<MockHttpServletResponse> responses = race("/api/routes", route(tag + " race", null));
        assertExactlyOneCreated(responses);
        Integer stored = jdbc.queryForObject("SELECT count(*) FROM is2_route WHERE upper(name) = upper(?)",
                Integer.class, tag + " race");
        assert stored == 1 : stored;
    }

    @Test
    void concurrentCreationOfLocationsWithSameNameCreatesExactlyOne() throws Exception {
        List<MockHttpServletResponse> responses = race("/api/locations", location(tag + " spot", null));
        assertExactlyOneCreated(responses);
        Integer stored = jdbc.queryForObject("SELECT count(*) FROM is2_location WHERE upper(name) = upper(?)",
                Integer.class, tag + " spot");
        assert stored == 1 : stored;
    }

    private List<MockHttpServletResponse> race(String url, String body) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(WRITERS);
        try {
            List<Future<MockHttpServletResponse>> futures = new ArrayList<>();
            for (int i = 0; i < WRITERS; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body))
                            .andReturn().getResponse();
                }));
            }
            start.countDown();
            List<MockHttpServletResponse> responses = new ArrayList<>();
            for (Future<MockHttpServletResponse> future : futures) {
                responses.add(future.get());
            }
            return responses;
        } finally {
            pool.shutdownNow();
        }
    }

    private void assertExactlyOneCreated(List<MockHttpServletResponse> responses) throws Exception {
        int created = 0;
        int conflicts = 0;
        for (MockHttpServletResponse response : responses) {
            if (response.getStatus() == 201) {
                created++;
            } else if (response.getStatus() == 409) {
                String code = om.readTree(response.getContentAsString()).get("error").asText();
                assert code.equals("UNIQUENESS_VIOLATION") || code.equals("TRANSACTION_CONFLICT") : code;
                conflicts++;
            }
        }
        assert created == 1 : "expected one created object, got " + created;
        assert conflicts == WRITERS - 1 : "expected " + (WRITERS - 1) + " conflicts, got " + conflicts;
    }

    private void expectConflict(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                                String body, String message) throws Exception {
        mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("UNIQUENESS_VIOLATION"))
                .andExpect(jsonPath("$.message").value(message));
    }

    private JsonNode create(String url, String body, int expectedStatus) throws Exception {
        String response = mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return om.readTree(response);
    }

    private static String route(String name, String fromName) {
        String from = fromName == null ? "" : ",\"from\":{\"x\":1,\"y\":2,\"name\":\"" + fromName + "\"}";
        return "{\"name\":\"" + name + "\",\"coordinates\":{\"x\":1,\"y\":2}" + from + ",\"distance\":5}";
    }

    private static String location(String name, Integer version) {
        String nameField = name == null ? "" : ",\"name\":\"" + name + "\"";
        String versionField = version == null ? "" : ",\"version\":" + version;
        return "{\"x\":1,\"y\":2" + nameField + versionField + "}";
    }

    private MockMvc clientFor(String name) throws Exception {
        String response = anonymous.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"secret123\"}".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String token = om.readTree(response).get("accessToken").asText();
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultRequest(get("/").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .build();
    }
}
