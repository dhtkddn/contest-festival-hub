package kr.yeollimpyo.common.config;

import io.swagger.v3.oas.models.info.Info;
import java.util.ArrayList;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API 명세 설정. 응답은 null이어도 키를 항상 싣기 때문에(Jackson 기본) 모든 속성을 required로 표시하고,
 * null 가능 여부는 {@code @Nullable}로만 나타낸다. 웹 타입(openapi-typescript)이 "키는 있고 값이 null일 수 있음"을 정확히 갖게 된다.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenApiCustomizer allPropertiesRequired() {
        return openApi -> {
            openApi.info(new Info().title("열림표 API").version("v1"));
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) return;
            openApi.getComponents().getSchemas().values().forEach(schema -> {
                if (schema.getProperties() != null) {
                    schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
                }
            });
        };
    }
}
