package au.edu.sydney.research.keycloak.researchid.handover;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jakarta.ws.rs.core.UriBuilder;
import org.junit.jupiter.api.Test;

class AafHandOverTest {

    private static final AafHandOver.Settings SYDNEY =
            new AafHandOver.Settings("aaf", "aaf-usyd", "idp_schac_home_organization", "sydney.edu.au");

    private static final UriBuilder AUTH =
            UriBuilder.fromUri("https://sign-in.example/realms/research-services/protocol/openid-connect/auth");

    private static Map<String, String> portalRequest() {
        Map<String, String> notes = new HashMap<>();
        notes.put("redirect_uri", "https://portal.example/api/auth/callback/broker");
        notes.put("state", "s1");
        notes.put("nonce", "n1");
        notes.put("scope", "openid email profile");
        notes.put("response_type", "code");
        notes.put("code_challenge", "c1");
        notes.put("code_challenge_method", "S256");
        notes.put("client_request_param_kc_idp_hint", "aaf");
        notes.put("client_request_param_entityID", "https://federation.example/idp");
        notes.put("iss", "https://sign-in.example/realms/research-services");
        notes.put("kc_action", "");
        return notes;
    }

    private static Map<String, List<String>> query(URI uri) {
        Map<String, List<String>> out = new HashMap<>();
        for (String pair : uri.getRawQuery().split("&")) {
            String[] kv = pair.split("=", 2);
            String key = java.net.URLDecoder.decode(kv[0], java.nio.charset.StandardCharsets.UTF_8);
            String value = java.net.URLDecoder.decode(kv[1], java.nio.charset.StandardCharsets.UTF_8);
            out.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(value);
        }
        return out;
    }

    @Test
    void appliesOnlyToTheSourceProviderWithTheValue() {
        assertThat(AafHandOver.applies(SYDNEY, "aaf", List.of("sydney.edu.au"))).isTrue();
        assertThat(AafHandOver.applies(SYDNEY, "aaf", List.of(" Sydney.EDU.au "))).isTrue();
        assertThat(AafHandOver.applies(SYDNEY, "aaf", List.of("unsw.edu.au"))).isFalse();
        assertThat(AafHandOver.applies(SYDNEY, "aaf", List.of())).isFalse();
        assertThat(AafHandOver.applies(SYDNEY, "aaf", null)).isFalse();
        // Never loops: the target provider itself is left alone.
        assertThat(AafHandOver.applies(SYDNEY, "aaf-usyd", List.of("sydney.edu.au"))).isFalse();
        assertThat(AafHandOver.applies(SYDNEY, "google", List.of("sydney.edu.au"))).isFalse();
    }

    @Test
    void repeatsTheClientsRequestThroughTheTargetProvider() {
        URI uri = AafHandOver.redirect(SYDNEY, AUTH, "research-portal", portalRequest()).orElseThrow();
        assertThat(uri.getPath()).isEqualTo("/realms/research-services/protocol/openid-connect/auth");
        Map<String, List<String>> q = query(uri);
        assertThat(q.get("client_id")).containsExactly("research-portal");
        assertThat(q.get("redirect_uri")).containsExactly("https://portal.example/api/auth/callback/broker");
        assertThat(q.get("state")).containsExactly("s1");
        assertThat(q.get("nonce")).containsExactly("n1");
        assertThat(q.get("scope")).containsExactly("openid email profile");
        assertThat(q.get("response_type")).containsExactly("code");
        assertThat(q.get("code_challenge")).containsExactly("c1");
        assertThat(q.get("code_challenge_method")).containsExactly("S256");
        assertThat(q.get("entityID")).containsExactly("https://federation.example/idp");
        // The old hint is replaced, never doubled; unrelated and empty notes aren't copied.
        assertThat(q.get("kc_idp_hint")).containsExactly("aaf-usyd");
        assertThat(q).doesNotContainKeys("iss", "kc_action");
    }

    @Test
    void keepsALinkingAction() {
        Map<String, String> notes = portalRequest();
        notes.put("kc_action", "idp_link:aaf");
        Map<String, List<String>> q = query(AafHandOver.redirect(SYDNEY, AUTH, "research-portal", notes).orElseThrow());
        assertThat(q.get("kc_action")).containsExactly("idp_link:aaf");
    }

    @Test
    void doesNothingWithoutARedirectUriOrClient() {
        Map<String, String> notes = portalRequest();
        notes.remove("redirect_uri");
        assertThat(AafHandOver.redirect(SYDNEY, AUTH, "research-portal", notes)).isEmpty();
        assertThat(AafHandOver.redirect(SYDNEY, AUTH, " ", portalRequest())).isEmpty();
    }

    @Test
    void refusesSettingsThatCouldLoopOrMatchNothing() {
        assertThatThrownBy(() -> new AafHandOver.Settings("aaf", "aaf", "a", "v")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AafHandOver.Settings("aaf", "aaf-usyd", "a", " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AafHandOver.Settings(null, "aaf-usyd", "a", "v")).isInstanceOf(IllegalArgumentException.class);
    }
}
