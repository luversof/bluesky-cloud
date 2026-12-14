package io.github.luversof.cloud.config.admin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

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
}
