package ru.itmo.is2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.alibaba.druid.pool.DruidDataSource;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ru.itmo.is2.cache.L2CacheLoggingAspect;
import ru.itmo.is2.cache.L2CacheStatisticsService;
import ru.itmo.is2.dto.cache.L2CacheStatsDto;
import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.model.Role;
import ru.itmo.is2.repository.AppUserRepository;
import ru.itmo.is2.service.RouteService;

@SpringBootTest
@AutoConfigureMockMvc
class Lab3IntegrationTest extends EmbeddedDatabaseTest {

    @Autowired
    DataSource dataSource;

    @Autowired
    InMemoryFileStorageService storage;

    @Autowired
    L2CacheStatisticsService cacheStatisticsService;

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
    void setUp() throws Exception {
        storage.reset();
        username = "lab3_" + UUID.randomUUID().toString().substring(0, 8);
        mvc = clientFor(username);
        tag = UUID.randomUUID().toString().substring(0, 8);
    }

    @AfterEach
    void tearDown() {
        reset(routeService);
        storage.reset();
        jdbc.update("DELETE FROM is2_route");
        jdbc.update("DELETE FROM is2_location");
        jdbc.update("DELETE FROM is2_coordinates");
    }

    @Test
    void usesDruidConnectionPoolWithConfiguredParameters() {
        assertThat(dataSource).isInstanceOf(DruidDataSource.class);
        DruidDataSource druid = (DruidDataSource) dataSource;
        assertThat(druid.getInitialSize()).isEqualTo(5);
        assertThat(druid.getMinIdle()).isEqualTo(5);
        assertThat(druid.getMaxActive()).isEqualTo(30);
        assertThat(druid.getValidationQuery()).isEqualTo("SELECT 1");
        assertThat(druid.isTestWhileIdle()).isTrue();
    }

    @Test
    void infinispanL2CacheTracksHitsMissesAndAopLoggingToggle() throws Exception {
        String createdBody = mvc.perform(post("/api/routes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s cached","coordinates":{"x":10,"y":20},"distance":42}
                                """.formatted(tag)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int routeId = om.readTree(createdBody).get("id").asInt();

        cacheStatisticsService.clearAll();
        cacheStatisticsService.resetStats();

        Logger aspectLogger = (Logger) LoggerFactory.getLogger(L2CacheLoggingAspect.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        aspectLogger.addAppender(appender);
        try {
            mvc.perform(put("/api/cache/logging")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"enabled\":false}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.loggingEnabled").value(false));

            mvc.perform(get("/api/routes/" + routeId)).andExpect(status().isOk());
            assertThat(appender.list).isEmpty();

            L2CacheStatsDto afterFirstRead = cacheStatisticsService.getSnapshot();
            long missesAfterFirst = afterFirstRead.getRegions().get("route-cache").getMisses();
            long hitsAfterFirst = afterFirstRead.getRegions().get("route-cache").getHits();
            assertThat(missesAfterFirst).isGreaterThanOrEqualTo(1);

            mvc.perform(put("/api/cache/logging")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"enabled\":true}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.loggingEnabled").value(true));

            mvc.perform(get("/api/routes/" + routeId)).andExpect(status().isOk());
            L2CacheStatsDto afterSecondRead = cacheStatisticsService.getSnapshot();
            long hitsAfterSecond = afterSecondRead.getRegions().get("route-cache").getHits();
            assertThat(hitsAfterSecond).isGreaterThan(hitsAfterFirst);
            assertThat(appender.list)
                    .anyMatch(event -> event.getFormattedMessage().contains("L2 JPA Cache statistics"));
        } finally {
            aspectLogger.detachAppender(appender);
        }

        int version = om.readTree(createdBody).get("version").asInt();
        mvc.perform(delete("/api/routes/" + routeId).param("version", String.valueOf(version)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/routes/" + routeId)).andExpect(status().isNotFound());
    }

    @Test
    void importStoresFileAndAllowsAuthorizedDownload() throws Exception {
        String content = """
                [{"name":"%s stored","coordinates":{"x":1,"y":2},"distance":15}]
                """.formatted(tag);
        String body = mvc.perform(multipart("/api/imports")
                        .file(new MockMultipartFile("file", "routes.json", "application/json",
                                content.getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.fileAvailable").value(true))
                .andExpect(jsonPath("$.storageObjectKey").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        JsonNode op = om.readTree(body);
        int opId = op.get("id").asInt();
        String key = op.get("storageObjectKey").asText();
        assertThat(storage.exists(key)).isTrue();
        assertThat(storage.count()).isEqualTo(1);

        byte[] downloaded = mvc.perform(get("/api/imports/" + opId + "/file"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("routes.json")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(downloaded, StandardCharsets.UTF_8)).isEqualTo(content);

        MockMvc otherUser = clientFor("other_" + UUID.randomUUID().toString().substring(0, 8));
        otherUser.perform(get("/api/imports/" + opId + "/file"))
                .andExpect(status().isForbidden());

        String adminName = "adm_" + UUID.randomUUID().toString().substring(0, 8);
        MockMvc admin = clientFor(adminName);
        AppUser adminUser = userRepository.findByUsername(adminName).orElseThrow();
        adminUser.setRole(Role.ADMIN);
        userRepository.saveAndFlush(adminUser);
        admin.perform(get("/api/imports/" + opId + "/file"))
                .andExpect(status().isOk());
    }

    @Test
    void twoPhaseRollbackWhenStorageFails() throws Exception {
        storage.setFailUploads(true);
        String content = """
                [{"name":"%s minio_down","coordinates":{"x":1,"y":2},"distance":15}]
                """.formatted(tag);

        mvc.perform(multipart("/api/imports")
                        .file(new MockMultipartFile("file", "routes.json", "application/json",
                                content.getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("STORAGE_UNAVAILABLE"));

        assertThat(storage.count()).isZero();
        mvc.perform(get("/api/routes").param("name", tag)).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/imports"))
                .andExpect(jsonPath("$.content[0].status").value("FAILED"))
                .andExpect(jsonPath("$.content[0].fileAvailable").value(false));
    }

    @Test
    void twoPhaseRollbackWhenDatabaseFailsAfterStoragePrepare() throws Exception {
        doThrow(new DataAccessResourceFailureException("Simulated PostgreSQL failure"))
                .when(routeService).create(any());

        String content = """
                [{"name":"%s db_down","coordinates":{"x":1,"y":2},"distance":15}]
                """.formatted(tag);

        mvc.perform(multipart("/api/imports")
                        .file(new MockMultipartFile("file", "routes.json", "application/json",
                                content.getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isInternalServerError());

        assertThat(storage.count()).isZero();
        mvc.perform(get("/api/routes").param("name", tag)).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/imports"))
                .andExpect(jsonPath("$.content[0].status").value("FAILED"))
                .andExpect(jsonPath("$.content[0].fileAvailable").value(false));
    }

    @Test
    void twoPhaseRollbackOnBusinessLogicRuntimeExceptionBetweenSources() throws Exception {
        String content = """
                [{"name":"%s biz_err","coordinates":{"x":1,"y":2},"distance":15}]
                """.formatted(tag);

        for (String fault : new String[]{"AFTER_STORAGE_PREPARE", "AFTER_DB_PREPARE", "AFTER_STORAGE_COMMIT"}) {
            mvc.perform(multipart("/api/imports")
                            .file(new MockMultipartFile("file", "routes.json", "application/json",
                                    content.getBytes(StandardCharsets.UTF_8)))
                            .param("simulateFailure", fault))
                    .andExpect(status().isInternalServerError());

            assertThat(storage.count()).as("storage must be empty after rollback for " + fault).isZero();
            mvc.perform(get("/api/routes").param("name", tag)).andExpect(jsonPath("$.totalElements").value(0));
        }
    }

    private MockMvc clientFor(String name) throws Exception {
        String body = anonymous.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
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
