package io.github.luversof.boot.preview;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
@AutoConfigureMockMvc
class PreviewControllerTests {

  @Autowired MockMvc mvc;

  @Test
  void bindsBlueskyPropertiesAndResolvesPlaceholders() throws Exception {
    mvc.perform(
            post("/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"profiles": ["k8sdev"], "properties": {
                      "who": "bluesky",
                      "bluesky-boot.core.properties.greeting": "hello ${who}",
                      "secret": "{cipher}AQB"
                    }}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.error").doesNotExist())
        .andExpect(jsonPath("$.blueskyBootVersion").value(Matchers.not(Matchers.startsWith("@"))))
        .andExpect(
            jsonPath("$.environment['bluesky-boot.core.properties.greeting']")
                .value("hello bluesky"))
        .andExpect(jsonPath("$.environment.secret").value("{cipher}AQB"))
        .andExpect(
            jsonPath("$.blueskyProperties.blueskyCoreProperties.properties.greeting")
                .value("hello bluesky"));
  }

  /** Config Admin 의 Pod 화면이 Runner 의 설정도 읽는다. */
  @Test
  void environmentIsReadable() throws Exception {
    mvc.perform(get("/actuator/env"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.propertySources").isNotEmpty());
  }

  /** 클러스터의 Prometheus 가 지표를 읽는다. */
  @Test
  void prometheusMetricsAreOpen() throws Exception {
    mvc.perform(get("/actuator/prometheus")).andExpect(status().isOk());
  }

  @Test
  void blueskyRefreshIsOpen() throws Exception {
    mvc.perform(post("/actuator/blueskyRefresh"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$").isArray());
  }

  /** 계산할 때 쓴 context 는 닫힌다. 그 뒤의 요청이 닫힌 context 를 보면 500 이 된다. */
  @Test
  void requestsStillWorkAfterPreview() throws Exception {
    for (var properties : List.of("{}", "{\"bluesky-boot.core.module-info\": \"not-an-object\"}")) {
      mvc.perform(
              post("/preview")
                  .header("User-Agent", "test")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"profiles\": [], \"properties\": " + properties + "}"))
          .andExpect(status().isOk());
      mvc.perform(get("/metadata").header("User-Agent", "test")).andExpect(status().isOk());
    }
  }

  @Test
  void bindingFailureComesBackAsError() throws Exception {
    mvc.perform(
            post("/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"profiles": [], "properties": {"bluesky-boot.core.module-info": "not-an-object"}}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.error").value(Matchers.containsString("bluesky-boot.core")));
  }

  @Test
  void modulesShowTheirMergedValues() throws Exception {
    mvc.perform(
            post("/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"profiles": [], "properties": {
                      "bluesky-boot.core.module-names": "board,blog",
                      "bluesky-boot.core.module-groups.site": "board",
                      "bluesky-boot.web.cookie.name": "common",
                      "bluesky-boot.web.cookie.modules.blog.name": "blog-cookie",
                      "bluesky-boot.web.cookie.modules.typo.name": "lost"
                    }}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.error").doesNotExist())
        .andExpect(jsonPath("$.modules[0].name").doesNotExist())
        .andExpect(jsonPath("$.modules[*].name", Matchers.hasItems("blog", "board")))
        .andExpect(jsonPath("$.modules[?(@.name == 'board')].groups[0]").value("site"))
        .andExpect(
            jsonPath(
                    "$.modules[?(@.name == 'blog')].values[?(@.prefix == 'bluesky-boot.web.cookie' && @.key == 'name' && @.own == true)].value")
                .value("blog-cookie"))
        .andExpect(
            jsonPath(
                    "$.modules[?(@.name == 'board')].values[?(@.prefix == 'bluesky-boot.web.cookie' && @.key == 'name' && @.own == false)].value")
                .value("common"))
        .andExpect(jsonPath("$.warnings").value("bluesky-boot.web.cookie.modules.typo"));
  }

  @Test
  void metadataExpandsModuleKeys() throws Exception {
    mvc.perform(get("/metadata"))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath(
                "$[*].name",
                Matchers.hasItems(
                    "bluesky-boot.core.module-names",
                    "bluesky-boot.core.module-groups.*",
                    "bluesky-boot.core.modules.*.module-info",
                    "bluesky-boot.web.cookie.modules.*.name",
                    "bluesky-boot.web.cookie.groups.*.max-age")))
        .andExpect(
            jsonPath("$[*].name", Matchers.not(Matchers.hasItem("bluesky-boot.core.parent"))))
        .andExpect(
            jsonPath("$[?(@.name == 'bluesky-boot.core.resolve-type')].values[0]").value("domain"));
  }
}
