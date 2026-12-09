package io.github.luversof.boot.preview;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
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
}
