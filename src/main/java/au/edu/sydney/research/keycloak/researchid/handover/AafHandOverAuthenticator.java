package au.edu.sydney.research.keycloak.researchid.handover;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.authenticators.broker.AbstractIdpAuthenticator;
import org.keycloak.authentication.authenticators.broker.util.SerializedBrokeredIdentityContext;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.protocol.oidc.OIDCLoginProtocolService;
import org.keycloak.sessions.AuthenticationSessionModel;

/**
 * First step of the realm's first broker login flow: hands a first sign-in through one provider
 * to another when an imported attribute says so (see {@link AafHandOver}). Otherwise it
 * succeeds without doing anything and the flow carries on. It's REQUIRED, not ALTERNATIVE:
 * Keycloak ignores alternatives in a flow that has required steps.
 *
 * <p>Only the first broker login flow sees a sign-in whose provider link doesn't exist yet,
 * which is exactly the case to catch: a University of Sydney login arriving through
 * {@code aaf} is never linked there, so it always reaches this step.
 */
public final class AafHandOverAuthenticator implements Authenticator {

    private static final Logger LOG = Logger.getLogger(AafHandOverAuthenticator.class);

    @Override
    public void authenticate(AuthenticationFlowContext context) {
        Optional<AafHandOver.Settings> settings = settings(context.getAuthenticatorConfig());
        AuthenticationSessionModel authSession = context.getAuthenticationSession();
        SerializedBrokeredIdentityContext brokered =
                SerializedBrokeredIdentityContext.readFromAuthenticationSession(authSession, AbstractIdpAuthenticator.BROKERED_CONTEXT_NOTE);
        if (settings.isEmpty() || brokered == null) {
            context.success();
            return;
        }
        AafHandOver.Settings s = settings.get();
        List<String> values = brokered.getAttribute(s.attribute());
        if (!AafHandOver.applies(s, brokered.getIdentityProviderId(), values)) {
            context.success();
            return;
        }
        RealmModel realm = context.getRealm();
        Map<String, String> notes = authSession.getClientNotes();
        Optional<URI> to = AafHandOver.redirect(
                s, OIDCLoginProtocolService.authUrl(context.getUriInfo()).resolveTemplate("realm", realm.getName()),
                authSession.getClient().getClientId(), notes);
        if (to.isEmpty()) {
            LOG.warnf("Hand-over from %s to %s skipped: not an OpenID Connect request (realm %s)",
                    s.sourceAlias(), s.targetAlias(), realm.getName());
            context.success();
            return;
        }
        LOG.infof("First sign-in through %s handed over to %s (realm %s)", s.sourceAlias(), s.targetAlias(), realm.getName());
        context.getEvent().detail("handed_over_to", s.targetAlias());
        context.forceChallenge(Response.seeOther(to.get()).build());
    }

    static Optional<AafHandOver.Settings> settings(AuthenticatorConfigModel config) {
        if (config == null || config.getConfig() == null) {
            return Optional.empty();
        }
        Map<String, String> c = config.getConfig();
        try {
            return Optional.of(new AafHandOver.Settings(
                    c.get(AafHandOverAuthenticatorFactory.SOURCE),
                    c.get(AafHandOverAuthenticatorFactory.TARGET),
                    c.get(AafHandOverAuthenticatorFactory.ATTRIBUTE),
                    c.get(AafHandOverAuthenticatorFactory.VALUE)));
        } catch (IllegalArgumentException e) {
            LOG.warn("AAF hand-over is misconfigured and does nothing: " + e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void action(AuthenticationFlowContext context) {
        context.success();
    }

    @Override
    public boolean requiresUser() {
        return false;
    }

    @Override
    public boolean configuredFor(KeycloakSession session, RealmModel realm, UserModel user) {
        return true;
    }

    @Override
    public void setRequiredActions(KeycloakSession session, RealmModel realm, UserModel user) {
        // None.
    }

    @Override
    public void close() {
        // Nothing to release.
    }
}
