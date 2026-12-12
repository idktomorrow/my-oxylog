package com.myoxylog.pwa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;

import com.myoxylog.support.IntegrationTest;

/**
 * The files Android Chrome needs to offer "add to home screen" are served to anyone, without a
 * login, with the content types browsers expect.
 */
class InstallableAppTest extends IntegrationTest {

    @Test
    void manifestIsPublicAndDescribesAStandaloneApp() {
        Map<String, Object> manifest = http.get().uri("/manifest.webmanifest")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.parseMediaType("application/manifest+json"))
                .expectBody(new ParameterizedTypeReference<Map<String, Object>>() {})
                .returnResult().getResponseBody();

        assertThat(manifest).containsEntry("name", "마이 옥시로그")
                .containsEntry("display", "standalone")
                .containsEntry("start_url", "/")
                .containsKey("short_name");
        assertThat(manifest.get("prefer_related_applications")).isNotEqualTo(true);
        List<Object> sizes = ((List<?>) manifest.get("icons")).stream()
                .map(i -> ((Map<?, ?>) i).get("sizes")).map(Object.class::cast).toList();
        assertThat(sizes).contains("192x192", "512x512");
    }

    @Test
    void everyManifestIconIsAPublicPng() {
        Map<String, Object> manifest = http.get().uri("/manifest.webmanifest")
                .exchange()
                .expectBody(new ParameterizedTypeReference<Map<String, Object>>() {})
                .returnResult().getResponseBody();

        for (Object icon : (List<?>) manifest.get("icons")) {
            String src = (String) ((Map<?, ?>) icon).get("src");
            byte[] png = http.get().uri(src)
                    .exchange()
                    .expectStatus().isOk()
                    .expectHeader().contentType(MediaType.IMAGE_PNG)
                    .expectBody(byte[].class)
                    .returnResult().getResponseBody();
            // PNG signature: the file is a real image, not an HTML fallback page.
            assertThat(png).startsWith(0x89, 'P', 'N', 'G');
        }
    }

    @Test
    void appleTouchIconIsAPublicPng() {
        http.get().uri("/apple-touch-icon.png")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType(MediaType.IMAGE_PNG);
    }

    @Test
    void serviceWorkerIsPublicJavaScriptThatIsNeverCachedByTheBrowser() {
        http.get().uri("/sw.js")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.parseMediaType("text/javascript"))
                .expectHeader().value("Cache-Control", v -> assertThat(v).contains("no-cache"));
    }

    @Test
    void apiStillRequiresLogin() {
        http.get().uri("/api/me").exchange().expectStatus().isUnauthorized();
    }
}
