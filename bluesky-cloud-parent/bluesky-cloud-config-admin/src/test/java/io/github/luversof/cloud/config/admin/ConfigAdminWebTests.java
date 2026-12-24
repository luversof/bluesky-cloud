package io.github.luversof.cloud.config.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.stringContainsInOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import io.github.luversof.boot.security.crypto.factory.TextEncryptorFactories;

/** 미리 컴파일된 화면 · 편집 → 반영 흐름 · 로그인 · 허용 목록 · CSRF 를 본다. */
@SpringBootTest(args = "--spring.config.location=classpath:/test-application.properties")
@AutoConfigureMockMvc
class ConfigAdminWebTests {

  private static final String TARGET = "application=web-test&profile=&label=master";

  /** test-application.properties 의 허용 목록에 있는 계정. */
  private static final RequestPostProcessor ALLOWED =
      oauth2Login().attributes(attributes -> attributes.put("login", "allowed-user"));

  @Autowired private MockMvc mvc;

  @Autowired private gg.jte.TemplateEngine templateEngine;

  @Autowired
  private org.springframework.boot.webmvc.autoconfigure.error.ErrorViewResolver errorViewResolver;

  @Autowired private JdbcClient jdbc;

  @Autowired private PreviewService previewService;

  @Autowired private ConfigEditService editService;

  @Autowired
  @Qualifier("textEncryptor")
  private TextEncryptor textEncryptor;

  @Test
  void editDiffPublishHistory() throws Exception {
    jdbc.sql(
            "INSERT INTO config_property (application, label, property_key, property_value)"
                + " VALUES ('web-test', 'master', 'greeting', 'hello')")
        .update();

    mvc.perform(get("/").with(ALLOWED)).andExpect(status().isOk());
    mvc.perform(get("/edit?application=application").with(ALLOWED))
        .andExpect(content().string(containsString(">web-test</option>")));
    mvc.perform(get("/edit?" + TARGET).with(ALLOWED))
        .andExpect(content().string(containsString(">greeting=hello\n</textarea>")))
        // 편집기는 이 운영 값과 다른 줄을 칠한다
        .andExpect(content().string(containsString("data-original=\"greeting=hello\n\"")))
        .andExpect(content().string(containsString(">(profile 없음) · 키 1</option>")))
        .andExpect(content().string(containsString("name=\"_csrf\"")));

    mvc.perform(stage("greeting=hi\nbroken line").with(ALLOWED).with(csrf()))
        .andExpect(status().isBadRequest())
        .andExpect(content().string(containsString("2번째 줄에 = 가 없습니다")))
        .andExpect(content().string(containsString("greeting=hi\nbroken line</textarea>")));

    mvc.perform(stage("greeting=<b>hi</b>\n").with(ALLOWED).with(csrf()))
        .andExpect(redirectedUrl("/diff?" + TARGET));

    mvc.perform(get("/diff?" + TARGET).with(ALLOWED))
        .andExpect(content().string(containsString("&lt;b&gt;hi&lt;/b&gt;")))
        .andExpect(content().string(containsString("반영할까요?")))
        .andExpect(content().string(not(containsString("<b>hi</b>"))));

    mvc.perform(form(post("/publish"), "").with(ALLOWED).with(csrf()))
        .andExpect(redirectedUrl("/refresh?" + TARGET));
    // 반영 뒤에는 그 대상을 받는 인스턴스를 고른 Pod 화면으로 간다(테스트 인스턴스는 설정을 읽을 수 없어 고른 곳이 없다)
    mvc.perform(get("/refresh?" + TARGET).with(ALLOWED))
        .andExpect(redirectedUrl("/refresh"))
        .andExpect(
            flash()
                .attribute(
                    "notice",
                    containsString("web-test / (profile 없음) / master 를 받는 인스턴스를 찾지 못했습니다")));
    mvc.perform(
            form(
                    post("/refresh"),
                    "&mode=REFRESH&instance=web-test-service%2Fweb-test-1&send=web-test-service%2Fweb-test-1")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("실패 1곳")));
    assertThat(
            jdbc.sql(
                    "SELECT property_value FROM config_property WHERE application = 'web-test'"
                        + " AND property_key = 'greeting'")
                .query(String.class)
                .single())
        .isEqualTo("<b>hi</b>");
    mvc.perform(get("/history?" + TARGET).with(ALLOWED))
        .andExpect(
            content()
                .string(
                    containsString("<td data-published-by data-publish-meta>allowed-user</td>")))
        .andExpect(content().string(containsString("data-row-filter=\"#publish-history\"")));
    // 모든 대상의 이력은 목록 아래가 아니라 우상단 단추로 가는 따로 된 화면에 있다
    mvc.perform(get("/").with(ALLOWED))
        .andExpect(content().string(containsString("data-entry=\"web-test\"")))
        .andExpect(content().string(containsString("href=\"/history/all\"")))
        .andExpect(content().string(not(containsString("id=\"publish-history\""))));
    mvc.perform(get("/history/all").with(ALLOWED))
        .andExpect(content().string(containsString("Config Properties 반영 이력")))
        .andExpect(content().string(containsString("data-row-filter=\"#publish-history\"")))
        .andExpect(content().string(containsString(">web-test / (profile 없음) / master</a>")));
    // Pod 모듈 편집 이력은 bluesky-boot 설정만: greeting 은 빠진다
    mvc.perform(get("/modules/history").with(ALLOWED))
        .andExpect(content().string(containsString("Pod 모듈 편집 반영 이력")))
        .andExpect(content().string(containsString("반영 이력이 없습니다.")));
  }

  /** 저장은 글 전체로 초안을 새로 만들어, 연 뒤에 바뀐 값을 알아채지 못하면 고치지 않은 줄까지 되돌린다. */
  @Test
  void stageRefusesWhenValuesChangedAfterTheScreenWasOpened() throws Exception {
    var target = new ConfigTarget("two-tabs", null, null);
    mvc.perform(stageTo("two-tabs", "a=1\nb=1\n")).andExpect(status().is3xxRedirection());
    editService.publish(target, "x");
    var opened = opened("two-tabs");
    mvc.perform(get("/edit?application=two-tabs").with(ALLOWED))
        .andExpect(content().string(containsString("name=\"opened\" value=\"" + opened + "\"")));
    // 다른 탭에서 b 를 바꾸고 c 를 더해 반영했다
    mvc.perform(stageTo("two-tabs", "a=1\nb=2\nc=3\n")).andExpect(status().is3xxRedirection());
    editService.publish(target, "x");

    for (var stale : new String[] {opened, ""}) {
      mvc.perform(
              post("/stage")
                  .param("application", "two-tabs")
                  .param("profile", "")
                  .param("label", "master")
                  .param("opened", stale)
                  .param("text", "a=9\nb=1\n")
                  .with(ALLOWED)
                  .with(csrf()))
          .andExpect(status().isBadRequest())
          .andExpect(content().string(containsString("화면을 연 뒤 불러온 값이 바뀌어")))
          .andExpect(content().string(containsString("a=9\nb=1\n</textarea>")))
          // 다시 눌러도 막히게 처음 지문을 그대로 둔다
          .andExpect(content().string(containsString("name=\"opened\" value=\"" + stale + "\"")));
    }
    assertThat(editService.changes(target)).isEmpty();
  }

  @Test
  void modulePreviewIsAMenuAndShowsErrorsInPlace() throws Exception {
    mvc.perform(get("/modules?source=service:web-test-service").with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(
            content()
                .string(
                    containsString("value=\"service:web-test-service\" selected>web-test-service")))
        .andExpect(content().string(containsString("href=\"/modules\" aria-current=\"page\"")))
        // 왼쪽 메뉴는 설정 반영(고치고 알리는 차례) · 운영 현황(보기만) 두 묶음
        .andExpect(content().string(containsString("aria-labelledby=\"side-group-publish\"")))
        .andExpect(content().string(containsString("aria-labelledby=\"side-group-status\"")))
        .andExpect(content().string(containsString("<script src=\"/js/editor-lines.js\"")))
        // 모듈 복사 같은 해낸 일은 오류(빨강)가 아니라 초록 안내로 알린다
        .andExpect(
            content()
                .string(
                    stringContainsInOrder(
                        "alert-success", "role=\"status\" data-alert=\"module-notice\"")));
    mvc.perform(post("/modules/preview").param("text", "# 주석\n").with(ALLOWED).with(csrf()))
        .andExpect(content().string(containsString("왼쪽에 설정을 쓰거나")));
    mvc.perform(post("/modules/preview").param("text", "a=1\nbroken").with(ALLOWED).with(csrf()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("2번째 줄에 = 가 없습니다")));
    mvc.perform(post("/modules/preview").param("text", "a=1").with(ALLOWED).with(csrf()))
        .andExpect(content().string(containsString("Preview Runner 가 떠 있지 않습니다")));
  }

  @Test
  void podPropertiesSavesOnlyForARunningServiceThatReadsItsOwnTarget() throws Exception {
    // 서비스를 불러와야 저장할 수 있다: 저장 막대는 처음엔 숨기고, 저장 대상은 서버가 서비스 설정으로 정한다
    mvc.perform(get("/modules").with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(
            content()
                .string(
                    stringContainsInOrder(
                        "action=\"/modules/stage\"",
                        "name=\"_csrf\"",
                        "name=\"service\"",
                        "data-module-save-bar hidden")))
        .andExpect(content().string(containsString("<b>1</b>Config Properties 변경")))
        .andExpect(
            content().string(containsString("aria-label=\"Config Properties 와 Pod 모듈 편집의 차이\"")));
    mvc.perform(get("/").with(ALLOWED))
        .andExpect(
            content().string(containsString("aria-label=\"Config Properties 와 Pod 모듈 편집의 차이\"")));
    // 예전 모듈 편집 주소(대상을 단 /modules)는 그 대상의 Config Properties 편집으로 간다
    mvc.perform(get("/modules?application=module-test&label=master").with(ALLOWED))
        .andExpect(redirectedUrl("/edit?application=module-test&profile=&label=master"));
    // 떠 있지 않은 서비스에는 저장하지 않고 쓰던 글 그대로 까닭을 보인다
    mvc.perform(
            post("/modules/stage")
                .param("service", "NOT-RUNNING-SERVICE")
                .param("text", "bluesky-boot.core.module-names=a\n")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(status().isBadRequest())
        .andExpect(content().string(containsString("NOT-RUNNING-SERVICE 가 떠 있지 않습니다")))
        .andExpect(
            content().string(containsString("data-module-text>bluesky-boot.core.module-names=a")));
  }

  @Test
  void modulePreviewListsModulesWithTheirOwnValues() {
    var engine = gg.jte.TemplateEngine.createPrecompiled(gg.jte.ContentType.Html);
    var output = new gg.jte.output.StringOutput();
    var params = new java.util.HashMap<String, Object>();
    params.put("error", null);
    params.put(
        "response",
        new PreviewService.Response(
            "9",
            null,
            java.util.Map.of(),
            java.util.Map.of(),
            java.util.List.of(
                new PreviewService.Module(null, java.util.List.of(), java.util.List.of()),
                new PreviewService.Module(
                    "board",
                    java.util.List.of("site"),
                    java.util.List.of(
                        new PreviewService.Setting("bluesky-boot.web.cookie", "name", "<b>", true),
                        new PreviewService.Setting(
                            "bluesky-boot.web", "check-not-supported-browser", "true", false)))),
            java.util.List.of("bluesky-boot.web.cookie.modules.typo")));
    engine.render("modulesResult.jte", params, output);
    assertThat(output.toString())
        .contains(
            "data-module=\"\"",
            "data-module=\"board\"",
            "그룹 site",
            "data-section=\"board:bluesky-boot.web.cookie\"",
            "<tr data-own=\"true\">",
            "<tr data-own=\"false\">",
            "data-module-copy=\"board\"")
        .contains("&lt;b&gt;", "modules.typo");
    // 공통에는 복사 단추가 없다
    assertThat(output.toString()).containsOnlyOnce("data-module-copy=");
  }

  @Test
  void modulePreviewComparesOnePropertyAcrossModules() {
    var none = java.util.List.<String>of();
    var common = new PreviewService.Setting("p", "name", "base", false);
    var empty = new PreviewService.Setting("p", "empty", "", false);
    var response =
        new PreviewService.Response(
            "9",
            null,
            java.util.Map.of(),
            java.util.Map.of(),
            java.util.List.of(
                new PreviewService.Module(null, none, java.util.List.of(common, empty)),
                new PreviewService.Module("blog", none, java.util.List.of(common, empty)),
                new PreviewService.Module(
                    "board",
                    none,
                    java.util.List.of(
                        new PreviewService.Setting("p", "name", "mine", true),
                        empty,
                        new PreviewService.Setting("p", "only", "x", true)))),
            none);
    assertThat(response.properties())
        .isEqualTo(
            java.util.Map.of(
                "p",
                java.util.List.of(
                    new PreviewService.Property(
                        "name",
                        "base",
                        java.util.List.of("blog"),
                        java.util.Map.of("board", "mine")),
                    new PreviewService.Property(
                        "only", null, none, java.util.Map.of("board", "x")))));
  }

  @Test
  void bundlesAreSavedAndShown() throws Exception {
    mvc.perform(
            post("/bundles")
                .param("application", "web-bundle-app")
                .param("text", "web-bundle-app")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(status().isBadRequest())
        .andExpect(content().string(containsString("넣을 수 없습니다")));
    for (var name : new String[] {"shared-one", "shared-two"}) {
      mvc.perform(post("/bundle-definitions").param("name", name).with(ALLOWED).with(csrf()))
          .andExpect(redirectedUrl("/edit?application=" + name + "&profile=&label=master"));
    }
    mvc.perform(post("/bundle-definitions").param("name", "shared-one").with(ALLOWED).with(csrf()))
        .andExpect(status().isBadRequest())
        .andExpect(content().string(containsString("이미 있는 Bundle")));
    mvc.perform(
            post("/bundles")
                .param("application", "web-bundle-app")
                .param("text", "shared-one\nshared-two")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(
            redirectedUrl(
                "/edit?application=web-bundle-app&profile=&label=master&bundlesSaved=true"));
    mvc.perform(get("/edit?application=web-bundle-app&bundlesSaved=true").with(ALLOWED))
        .andExpect(
            content()
                .string(
                    stringContainsInOrder(
                        "refresh 요청",
                        // 저장은 받는 순서(뒤가 이김), 화면은 우선순위가 높은 것부터
                        "data-id=\"shared-two\"",
                        "data-id=\"shared-one\"",
                        "Bundle 변경 이력 (1)",
                        "<td>allowed-user</td>")));
    mvc.perform(get("/edit?application=web-bundle-app").with(ALLOWED))
        .andExpect(
            content()
                .string(
                    stringContainsInOrder(
                        "data-target-text",
                        "data-layer=\"shared-two\"",
                        "data-layer=\"shared-one\"",
                        "data-layer=\"application\"")));
    // 편집 제목의 application 셀렉트는 공통 설정 · Bundle · Application 으로 묶는다. Bundle 화면은 Bundle 마다 포함한 앱을 보인다
    mvc.perform(get("/edit?application=web-bundle-app").with(ALLOWED))
        .andExpect(
            content()
                .string(
                    stringContainsInOrder(
                        "label=\"공통 설정\"",
                        "label=\"Bundle\"",
                        ">shared-one</option>",
                        "label=\"Application\"",
                        ">web-bundle-app</option>",
                        "data-new")));
    mvc.perform(get("/").with(ALLOWED))
        .andExpect(
            content().string(containsString("data-entry=\"shared-two\" data-kind=\"bundle\"")))
        .andExpect(content().string(containsString("title=\"web-bundle-app 편집\"")))
        .andExpect(content().string(containsString("title=\"shared-one 편집\"")));
    // 바뀐 점은 깔리는 Bundle 을 운영 값으로 계산하므로, Bundle 의 반영 안 한 초안을 알리고 그리로 보낸다
    mvc.perform(get("/diff?application=web-bundle-app").with(ALLOWED))
        .andExpect(content().string(not(containsString("깔리는 출처에 반영 안 한 초안"))));
    mvc.perform(
            post("/stage")
                .param("application", "shared-one")
                .param("profile", "")
                .param("label", "master")
                .param("opened", opened("shared-one"))
                .param("text", "bundle.pending=1")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(status().is3xxRedirection());
    mvc.perform(get("/diff?application=web-bundle-app").with(ALLOWED))
        .andExpect(
            content()
                .string(
                    stringContainsInOrder(
                        "깔리는 출처에 반영 안 한 초안",
                        "href=\"/diff?application=shared-one&amp;profile=&amp;label=master\"",
                        "shared-one / (profile 없음) / master (1)")));
    mvc.perform(get("/diff?application=shared-one").with(ALLOWED))
        .andExpect(content().string(not(containsString("깔리는 출처에 반영 안 한 초안"))));
  }

  @Test
  void podSourcesMergeDraftsInConfigServerOrderAndTellWhereEachLives() throws Exception {
    mvc.perform(
            post("/bundle-definitions").param("name", "drafts-bundle").with(ALLOWED).with(csrf()))
        .andExpect(status().is3xxRedirection());
    mvc.perform(
            post("/bundles")
                .param("application", "drafts-app")
                .param("text", "drafts-bundle")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(status().is3xxRedirection());
    // 운영 값: drafts-app 의 k=app. 초안: Bundle 에 k · b, 앱에 k
    mvc.perform(stageTo("drafts-app", "k=app\n")).andExpect(status().is3xxRedirection());
    mvc.perform(
            post("/publish")
                .param("application", "drafts-app")
                .param("profile", "")
                .param("label", "master")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(status().is3xxRedirection());
    mvc.perform(stageTo("drafts-bundle", "k=bundle\nb=only-bundle\n"))
        .andExpect(status().is3xxRedirection());
    mvc.perform(stageTo("drafts-app", "k=app2\n")).andExpect(status().is3xxRedirection());

    var app = new ConfigTarget("drafts-app", null, null);
    var bundle = new ConfigTarget("drafts-bundle", null, null);
    assertThat(previewService.sources(List.of("other", "drafts-app"), List.of("k8s"), null))
        .as(
            "config server 순서(뒤가 이김): profile 없는 값 먼저, application → 묻는 application 마다 그 Bundle 다음 그 application")
        .containsExactly(
            new ConfigTarget("application", null, null),
            new ConfigTarget("other", null, null),
            bundle,
            app,
            new ConfigTarget("application", "k8s", null),
            new ConfigTarget("other", "k8s", null),
            new ConfigTarget("drafts-bundle", "k8s", null),
            new ConfigTarget("drafts-app", "k8s", null));
    var sources = previewService.sources(app);
    assertThat(previewService.draftTargets(sources))
        .as("초안이 있는 대상, 우선순위 높은 것부터")
        .extracting(TargetSummary::target)
        .containsExactly(app, bundle);
    assertThat(previewService.draftChanges(sources))
        .as("초안을 모두 반영하면 바뀌는 키와 그 초안 위치. Bundle 의 k 초안은 앱 값에 가려 앱 초안이 위치다")
        .containsExactly(
            new PreviewService.DraftChange("b", null, "only-bundle", bundle),
            new PreviewService.DraftChange("k", "app", "app2", app));

    // 반영 목록 · 바뀐 점이 서로 잇는다: 반영 목록에서 연 바뀐 점은 돌아가는 길을 보이고, 반영 · 버리면 목록으로 돌아간다
    mvc.perform(get("/modules/drafts?service=NOT-RUNNING-SERVICE").with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("반영 목록 · NOT-RUNNING-SERVICE")))
        .andExpect(content().string(containsString("NOT-RUNNING-SERVICE 가 떠 있지 않습니다")))
        .andExpect(content().string(containsString("<b>1</b>Config Properties 변경")));
    mvc.perform(
            get("/diff?application=drafts-bundle&profile=&label=master&service=board-service")
                .with(ALLOWED))
        .andExpect(content().string(containsString("board-service 반영 목록의 대상 하나입니다")))
        .andExpect(content().string(containsString("name=\"service\" value=\"board-service\"")))
        .andExpect(content().string(not(containsString("깔리는 출처에 반영 안 한 초안"))));
    mvc.perform(
            post("/publish")
                .param("application", "drafts-bundle")
                .param("profile", "")
                .param("label", "master")
                .param("service", "board-service")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(redirectedUrl("/modules/drafts?service=board-service"));
    assertThat(previewService.draftTargets(sources))
        .extracting(TargetSummary::target)
        .containsExactly(app);
  }

  /** 지금 편집 화면을 열면 받는 지문(profile 없음, master). */
  private String opened(String application) {
    return ConfigEditService.fingerprint(
        editService.text(new ConfigTarget(application, null, null)));
  }

  /** 대상(profile 없음, master)에 초안을 둔다. */
  private MockHttpServletRequestBuilder stageTo(String application, String text) {
    return post("/stage")
        .param("application", application)
        .param("profile", "")
        .param("label", "master")
        .param("opened", opened(application))
        .param("text", text)
        .with(ALLOWED)
        .with(csrf());
  }

  @Test
  void decryptShowsPlainValueOutsideTheTextarea() throws Exception {
    jdbc.sql(
            "INSERT INTO config_property (application, label, property_key, property_value)"
                + " VALUES ('web-cipher', 'master', 'db.password', ?), ('web-cipher', 'master',"
                + " 'broken', '{cipher}not-a-cipher'), ('web-cipher', 'master', 'api.key', ?)")
        .params(
            "{cipher}" + textEncryptor.encrypt("s3cret"),
            TextEncryptorFactories.getDelegatingTextEncryptor().encrypt("app-s3cret"))
        .update();

    mvc.perform(get("/edit?application=web-cipher").with(ALLOWED))
        .andExpect(content().string(not(containsString("s3cret"))));
    mvc.perform(get("/edit?application=web-cipher&decrypt=true").with(ALLOWED))
        .andExpect(
            content().string(containsString("<code class=\"mono\" data-decrypted>s3cret</code>")))
        .andExpect(
            content()
                .string(containsString("<code class=\"mono\" data-decrypted>app-s3cret</code>")))
        .andExpect(content().string(containsString("풀 수 없음")))
        .andExpect(content().string(not(containsString("db.password=s3cret"))));
  }

  @Test
  void encryptMakesAValueTheAppDecryptsWithoutEchoingThePlainText() throws Exception {
    var html =
        mvc.perform(
                post("/encrypt")
                    .param("application", "web-cipher")
                    .param("plain", "plain-s3cret")
                    .with(ALLOWED)
                    .with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("plain-s3cret"))))
            .andReturn()
            .getResponse()
            .getContentAsString();
    var encrypted = html.replaceAll("(?s).*<code[^>]*data-encrypted>([^<]*)</code>.*", "$1");
    assertThat(encrypted).startsWith("{text}");
    assertThat(TextEncryptorFactories.getDelegatingTextEncryptor().decrypt(encrypted))
        .isEqualTo("plain-s3cret");
  }

  /** 브라우저로 없는 주소를 열면 JSON 원문이 아니라 404 오류 화면이 나온다. */
  @Test
  void unknownAddressShowsAnErrorPage() throws Exception {
    mvc.perform(get("/no-such-page").with(ALLOWED).accept("text/html"))
        .andExpect(status().isNotFound())
        .andExpect(content().string(containsString("주소가 없거나 바뀌었습니다.")));
  }

  /** 글을 쓰는 두 화면은 보내기 전에 로그인을 확인해 글을 잃지 않는다(js/keep-text.js). */
  @ParameterizedTest
  @ValueSource(strings = {"/edit?application=web-test", "/modules"})
  void textFormsCheckTheLoginBeforeSending(String url) throws Exception {
    mvc.perform(get(url).with(ALLOWED))
        .andExpect(content().string(containsString("data-keep-text")))
        .andExpect(content().string(containsString("data-alert=\"login-lost\"")))
        .andExpect(content().string(containsString("/js/keep-text.js")));
    mvc.perform(get("/").with(ALLOWED))
        .andExpect(content().string(containsString("name=\"_csrf\"")));
  }

  @Test
  void podMenuListsInstancesWithoutATarget() throws Exception {
    mvc.perform(get("/refresh").with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(
            content()
                .string(
                    containsString("<h1 class=\"text-xl font-semibold wrap-anywhere\">Pod</h1>")))
        .andExpect(
            content().string(containsString("data-pick-key=\"web-test-service/web-test-1\"")))
        .andExpect(
            content()
                .string(
                    containsString("value=\"BLUESKY\" data-endpoint=\"blueskyRefresh\" checked")))
        .andExpect(content().string(containsString("name=\"action\" value=\"read\"")))
        .andExpect(content().string(not(containsString("name=\"application\""))));
  }

  @Test
  void servicesMenuSummarizesEachServiceAndLinksToThePodScreen() throws Exception {
    mvc.perform(get("/services").with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("data-service-row=\"web-test-service\"")))
        .andExpect(
            content()
                .string(
                    containsString(
                        "href=\"/refresh?instance=web-test-service%2Fweb-test-1&amp;read=true\"")))
        .andExpect(content().string(containsString("확인 못 함 1곳")));
  }

  @Test
  void readMarksTheReadInstancesSoTheScreenOpensTheRefreshButton() throws Exception {
    mvc.perform(get("/refresh").with(ALLOWED))
        .andExpect(content().string(containsString("data-instance-picker data-read-keys=\"\"")));
    mvc.perform(
            post("/refresh")
                .param("action", "read")
                .param("instance", "web-test-service/web-test-1")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(redirectedUrl("/refresh?instance=web-test-service%2Fweb-test-1&read=true"));
    // 설정 조회는 주소로 돌려보내, 그 주소로 열어도 같은 조회가 나온다
    mvc.perform(
            get("/refresh")
                .param("instance", "web-test-service/web-test-1")
                .param("read", "true")
                .with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(
            content().string(containsString("data-read-keys=\"web-test-service/web-test-1\"")))
        // 읽지 못한 곳은 refresh 요청에서 뺀 채로 시작한다
        .andExpect(
            content()
                .string(
                    containsString(
                        "name=\"send\" value=\"web-test-service/web-test-1\" form=\"refresh-form\" data-send-pick data-pending=\"-1\">")))
        .andExpect(content().string(not(containsString("refresh 결과"))));
  }

  /** 설정(비밀값 포함)은 Config Admin 이 스스로 보낸 요청에만 보인다. */
  @Test
  void onlyConfigAdminItselfReadsItsActuatorWithoutLogin() throws Exception {
    mvc.perform(get("/actuator/env").header(SelfCall.HEADER, "guess"))
        .andExpect(status().is3xxRedirection());
    mvc.perform(get("/refresh").header(SelfCall.HEADER, SelfCall.KEY))
        .andExpect(status().is3xxRedirection());
    mvc.perform(get("/actuator/env").header(SelfCall.HEADER, SelfCall.KEY))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("propertySources")));
    mvc.perform(get("/actuator").header(SelfCall.HEADER, SelfCall.KEY)).andExpect(status().isOk());
    mvc.perform(post("/actuator/blueskyRefresh").header(SelfCall.HEADER, SelfCall.KEY))
        .andExpect(status().isOk());
  }

  /** 클러스터의 Prometheus 는 로그인하지 않고 지표를 읽는다. */
  @Test
  void prometheusReadsMetricsWithoutLogin() throws Exception {
    mvc.perform(get("/actuator/prometheus"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("jvm_memory_used_bytes")));
  }

  @Test
  void refreshGoesOnlyToTheCheckedInstances() throws Exception {
    mvc.perform(
            post("/refresh")
                .param("action", "send")
                .param("mode", "REFRESH")
                .param("instance", "web-test-service/web-test-1")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("0곳에 refresh 를 요청했습니다")));
  }

  @Test
  void refreshRequestsAreKeptInTheRefreshHistory() throws Exception {
    mvc.perform(
            post("/refresh")
                .param("action", "send")
                .param("mode", "REFRESH")
                .param("instance", "web-test-service/web-test-1")
                .param("send", "web-test-service/web-test-1")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("refresh 결과")));
    mvc.perform(get("/refresh/history").with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("data-refresh-history")))
        .andExpect(content().string(containsString("data-row-filter=\"#refresh-history\"")))
        .andExpect(content().string(containsString("allowed-user")))
        .andExpect(content().string(containsString("web-test-service")))
        .andExpect(content().string(containsString("실패")));
  }

  @Test
  void readWorksWithoutModeWhenNoRefreshEndpointIsOpen() throws Exception {
    // 고른 인스턴스에 refresh · blueskyRefresh 가 없으면 화면은 라디오를 모두 막아 mode 를 보내지 않는다
    mvc.perform(
            post("/refresh")
                .param("action", "read")
                .param("instance", "web-test-service/web-test-1")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(status().is3xxRedirection());
    mvc.perform(
            get("/refresh")
                .param("instance", "web-test-service/web-test-1")
                .param("read", "true")
                .with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("설정 조회")))
        // 칩을 바꾸면 js/refresh.js 가 이 주소를 받아 이 칸만 바꾼다
        .andExpect(content().string(containsString("data-read-area")));
  }

  @Test
  void anInstanceGoneFromTheAddressIsReplacedBySameServiceInstances() throws Exception {
    // Pod 가 다시 떠 주소의 인스턴스가 없어졌으면 같은 서비스의 지금 인스턴스를 고른 채로 연다(조회는 하지 않음)
    mvc.perform(get("/refresh").param("instance", "web-test-service/old-pod").with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(
            content()
                .string(
                    containsString("name=\"instance\" value=\"web-test-service/web-test-1\" />")))
        .andExpect(content().string(containsString("data-read-keys=\"\"")));
  }

  @Test
  void guideExplainsPrecedenceAndScreensCarryHelp() throws Exception {
    mvc.perform(get("/guide").with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("bluesky-project-k8sdev")))
        .andExpect(content().string(containsString("blueskyRefresh")));
    mvc.perform(get("/").with(ALLOWED))
        .andExpect(content().string(containsString("data-remember-open=\"properties\"")))
        .andExpect(content().string(containsString("role=\"tooltip\" class=\"help-tip\"")));
    mvc.perform(get("/edit?" + TARGET).with(ALLOWED))
        .andExpect(content().string(containsString("aria-label=\"대상 고르기 도움말\"")))
        .andExpect(
            content()
                .string(containsString("href=\"http://localhost:30101/web-test/default/master\"")));
  }

  @Test
  void serviceListOffersRestart() throws Exception {
    mvc.perform(get("/services").with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("aria-label=\"web-test-service 재시작\"")));
    mvc.perform(post("/services/restart").param("service", "web-test-service").with(ALLOWED))
        .andExpect(status().isForbidden());
    // 테스트 Pod 는 Deployment 의 것이 아니다
    mvc.perform(
            post("/services/restart")
                .param("service", "web-test-service")
                .with(ALLOWED)
                .with(csrf()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Deployment 를 찾지 못했습니다")));
  }

  @Test
  void otherNamespacesAreChosenAndOnlyViewed() throws Exception {
    mvc.perform(get("/services").with(ALLOWED))
        .andExpect(content().string(containsString("value=\"web-test-ns\">web-test-ns</option>")))
        .andExpect(content().string(not(containsString("web-test-redis:latest"))));
    mvc.perform(get("/services").param("namespace", "web-test-ns").with(ALLOWED))
        .andExpect(content().string(containsString("web-test-redis:latest")))
        .andExpect(content().string(not(containsString("data-confirm"))));
    mvc.perform(get("/services").param("namespace", "gone").with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("web-test-service 재시작")));
  }

  @Test
  void restartShowsUpInTheRefreshHistory(@Autowired RefreshHistoryService history)
      throws Exception {
    history.recordRestart(
        "web-test-service",
        new RestartService.Progress("web-test-deployment", false, "", null),
        "allowed-user");

    mvc.perform(get("/refresh/history").with(ALLOWED))
        .andExpect(content().string(containsString("deployment/web-test-deployment")))
        .andExpect(content().string(containsString("재시작 요청함")));
  }

  @Test
  void previewWithoutRunnerSaysSo() throws Exception {
    mvc.perform(get("/preview?" + TARGET).with(ALLOWED))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Preview Runner 가 discovery 에 없습니다.")));
  }

  @Test
  void anonymousIsSentToGithubLogin() throws Exception {
    mvc.perform(get("/edit?" + TARGET))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/oauth2/authorization/github"));
  }

  @Test
  void signedInButNotAllowedIsForbidden() throws Exception {
    mvc.perform(get("/").with(oauth2Login().attributes(attributes -> attributes.put("login", "x"))))
        .andExpect(status().isForbidden());
  }

  @Test
  void postWithoutCsrfIsForbidden() throws Exception {
    mvc.perform(stage("k=v").with(ALLOWED)).andExpect(status().isForbidden());
  }

  /** MockMvc 는 403 을 오류 화면으로 넘기지 않아 화면을 바로 그려 본다. */
  @Test
  void forbiddenPageDoesNotBlameTheAddress() {
    var view =
        errorViewResolver.resolveErrorView(
            null, org.springframework.http.HttpStatus.FORBIDDEN, java.util.Map.of());
    var page = new gg.jte.output.StringOutput();
    templateEngine.render("error/4xx.jte", view.getModel(), page);
    assertThat(page.toString()).contains("로그인이 바뀌었거나 권한이 없는 계정입니다.").doesNotContain("주소가 없거나");
  }

  @Test
  void staticFilesNeedNoLogin() throws Exception {
    mvc.perform(get("/css/main.css")).andExpect(status().isOk());
  }

  @Test
  void blankApplicationIsBadRequest() throws Exception {
    mvc.perform(get("/edit?application=").with(ALLOWED))
        .andExpect(status().isBadRequest())
        .andExpect(content().string(containsString("application 을 입력하세요.")));
  }

  /** 대상 + 편집한 전체 설정을 보낸다. */
  private MockHttpServletRequestBuilder stage(String text) {
    return post("/stage")
        .param("application", "web-test")
        .param("profile", "")
        .param("label", "master")
        .param("opened", opened("web-test"))
        .param("text", text);
  }

  /** 대상 + extra 를 form 으로 보낸다. */
  private static MockHttpServletRequestBuilder form(
      MockHttpServletRequestBuilder builder, String extra) {
    return builder
        .contentType("application/x-www-form-urlencoded")
        .content(TARGET + extra.replace("<", "%3C").replace(">", "%3E").replace("/", "%2F"));
  }

  /** k8s 대신 앱 Pod 하나(닿지 않는 주소). Runner Pod 는 없다. */
  @TestConfiguration
  static class Pods {

    @Bean
    @Primary
    PodLookup testPods() {
      return new PodLookup() {
        @Override
        public List<io.fabric8.kubernetes.api.model.Pod> apps() {
          return List.of(
              RefreshServiceTests.pod("web-test-service", "web-test-1", "127.0.0.1", 1, true));
        }

        @Override
        public List<io.fabric8.kubernetes.api.model.Pod> all() {
          var redis =
              PodRowTests.pod(
                  "web-test-redis",
                  true,
                  new io.fabric8.kubernetes.api.model.ContainerStateBuilder());
          redis.getMetadata().setNamespace("web-test-ns");
          return List.of(redis);
        }
      };
    }
  }
}
