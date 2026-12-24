package io.github.luversof.cloud.config.admin;

import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorViewResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;

import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;

@SpringBootApplication
public class Application {

  public static void main(String[] args) {
    SpringApplication.run(Application.class, args);
  }

  /**
   * k8s 안에서는 pod 의 ServiceAccount, 로컬에서는 kubeconfig 의 current-context(rancher-desktop)로 붙는다. k8s 에
   * 닿지 않을 때 화면이 기다리지 않게 다시 시도하지 않는다.
   */
  @Bean(destroyMethod = "close")
  KubernetesClient kubernetesClient() {
    var config = Config.autoConfigure(null);
    config.setRequestRetryBackoffLimit(0);
    return new KubernetesClientBuilder().withConfig(config).build();
  }

  @Bean
  PodLookup podLookup(KubernetesClient kubernetesClient) {
    return PodLookup.of(kubernetesClient);
  }

  /**
   * 브라우저에 오류 JSON 대신 화면을 보인다. jte 는 Spring Boot 가 error/4xx 뷰를 찾는 길(TemplateAvailabilityProvider)이
   * 없다.
   */
  @Bean
  ErrorViewResolver errorViewResolver() {
    return (request, status, model) ->
        status.is4xxClientError()
            ? new ModelAndView(
                "error/4xx", Map.of("forbidden", status == HttpStatus.FORBIDDEN), status)
            : new ModelAndView("error/5xx", status);
  }
}
