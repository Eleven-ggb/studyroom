package com.eleven.studyroom.config;


import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 文档配置（springdoc-openapi）。
 *
 * <p><b>访问地址：</b></p>
 * <ul>
 *   <li>Swagger UI：{@code http://localhost:8080/swagger-ui/index.html}</li>
 *   <li>OpenAPI JSON：{@code http://localhost:8080/v3/api-docs}</li>
 *   <li>OpenAPI YAML：{@code http://localhost:8080/v3/api-docs.yaml}（可直接导入 Apifox / Postman）</li>
 * </ul>
 *
 * <p><b>为什么全局挂一个 bearerAuth：</b>82 个接口里有 60 多个需要 token，
 * 逐个写 {@code @SecurityRequirement} 既啰嗦又容易漏。在 components 里声明一次
 * HTTP bearer（JWT）方案并作为全局安全项后，Swagger UI 右上角会出现 Authorize 按钮，
 * 填一次 token 即可调试全部接口。公开接口（登录/注册/门户列表/图片）即使声明了安全项，
 * 不带 token 也照常访问 —— springdoc 只是文档声明，不参与实际鉴权。</p>
 */
@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI studyRoomOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("自习室预约选座系统 API")
                        .version("V1.0")
                        .description("""
                                C 端前缀 /api，B 端前缀 /api/admin。
                                鉴权：除公开接口外均需请求头 Authorization: Bearer <accessToken>；
                                B 端接口还要求 token 的 aud=b。文件上传 POST /api/files/upload 双端通用。
                                """)
                        .contact(new Contact().name("studyroom-backend")))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME_NAME, new SecurityScheme()
                                .name(SECURITY_SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("登录接口返回的 accessToken，填写时不要带 Bearer 前缀")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
    }
}
