package au.edu.sydney.research.keycloak.researchid.handover;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import jakarta.ws.rs.core.UriBuilder;

/**
 * Decides whether a first sign-in through one identity provider should be handed to another,
 * and builds the address that does it. Pure, so it's tested without Keycloak.
 *
 * <p>Used for the University of Sydney (ADR 0059 in the portal): a person who picks the
 * University at AAF's institution list through the general {@code aaf} provider is sent on
 * through {@code aaf-usyd}, so their University of Sydney login is never stored as an
 * {@code aaf} link and lands on the account that already holds it.
 *
 * <p>The address repeats the client's own authorization request (from the authentication
 * session's client notes) with {@code kc_idp_hint} set to the target provider, so the client's
 * redirect URI, state, nonce and PKCE challenge carry through and it receives an ordinary
 * response.
 */
public final class AafHandOver {

    /** Settings: which provider and attribute value trigger it, and where it goes. */
    public record Settings(String sourceAlias, String targetAlias, String attribute, String value) {
        public Settings {
            if (sourceAlias == null || sourceAlias.isBlank() || targetAlias == null || targetAlias.isBlank()
                    || sourceAlias.equals(targetAlias) || attribute == null || attribute.isBlank()
                    || value == null || value.isBlank()) {
                throw new IllegalArgumentException("Source, target, attribute and value are required, and the source and target must differ");
            }
        }
    }

    /** Client notes copied onto the repeated request, by their parameter names. */
    static final Set<String> REQUEST_NOTES = Set.of(
            "redirect_uri", "state", "nonce", "scope", "response_type", "response_mode",
            "code_challenge", "code_challenge_method", "max_age", "prompt", "login_hint",
            "acr_values", "claims", "ui_locales", "kc_action");

    /** The prefix Keycloak gives other request parameters it keeps as client notes. */
    static final String EXTRA_PREFIX = "client_request_param_";

    /** Never repeated: the hint is set here, and a request object can't be rebuilt. */
    static final Set<String> NEVER = Set.of("kc_idp_hint", "client_id", "request", "request_uri");

    private AafHandOver() {}

    /**
     * Whether this brokered sign-in should be handed over: it came through the source provider
     * and the attribute holds the value (any of its values, compared without case).
     */
    public static boolean applies(Settings settings, String brokeredAlias, List<String> attributeValues) {
        if (!settings.sourceAlias().equals(brokeredAlias) || attributeValues == null) {
            return false;
        }
        String wanted = settings.value().trim().toLowerCase(Locale.ROOT);
        return attributeValues.stream()
                .filter(v -> v != null)
                .anyMatch(v -> v.trim().toLowerCase(Locale.ROOT).equals(wanted));
    }

    /**
     * The repeated authorization request, or empty when there's no redirect URI to return to (it
     * then isn't an OpenID Connect client request this can repeat).
     */
    public static Optional<URI> redirect(Settings settings, UriBuilder authEndpoint, String clientId, Map<String, String> clientNotes) {
        Map<String, String> params = new TreeMap<>();
        clientNotes.forEach((name, value) -> {
            if (value == null || value.isEmpty()) {
                return;
            }
            String param = name.startsWith(EXTRA_PREFIX) ? name.substring(EXTRA_PREFIX.length()) : name;
            boolean known = REQUEST_NOTES.contains(name) || name.startsWith(EXTRA_PREFIX);
            if (known && !NEVER.contains(param)) {
                params.put(param, value);
            }
        });
        if (!params.containsKey("redirect_uri") || clientId == null || clientId.isBlank()) {
            return Optional.empty();
        }
        UriBuilder builder = authEndpoint.clone().queryParam("client_id", clientId);
        params.forEach(builder::queryParam);
        builder.queryParam("kc_idp_hint", settings.targetAlias());
        return Optional.of(builder.build());
    }
}
