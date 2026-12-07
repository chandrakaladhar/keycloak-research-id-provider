package au.edu.sydney.research.keycloak.researchid.handover;

import java.util.List;
import org.keycloak.Config;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.AuthenticatorFactory;
import org.keycloak.models.AuthenticationExecutionModel.Requirement;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.provider.ProviderConfigProperty;
import org.keycloak.provider.ProviderConfigurationBuilder;

public final class AafHandOverAuthenticatorFactory implements AuthenticatorFactory {

    public static final String PROVIDER_ID = "aaf-hand-over";

    static final String SOURCE = "sourceAlias";
    static final String TARGET = "targetAlias";
    static final String ATTRIBUTE = "attribute";
    static final String VALUE = "value";

    private static final Requirement[] REQUIREMENTS = {Requirement.REQUIRED, Requirement.DISABLED};

    private static final AafHandOverAuthenticator SINGLETON = new AafHandOverAuthenticator();

    @Override
    public Authenticator create(KeycloakSession session) {
        return SINGLETON;
    }

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayType() {
        return "AAF hand-over";
    }

    @Override
    public String getHelpText() {
        return "In a first broker login flow: when a sign-in came through the source provider and an imported"
                + " attribute has the given value, repeats the client's request through the target provider instead.";
    }

    @Override
    public String getReferenceCategory() {
        return "aaf-hand-over";
    }

    @Override
    public boolean isConfigurable() {
        return true;
    }

    @Override
    public Requirement[] getRequirementChoices() {
        return REQUIREMENTS;
    }

    @Override
    public boolean isUserSetupAllowed() {
        return false;
    }

    @Override
    public List<ProviderConfigProperty> getConfigProperties() {
        return ProviderConfigurationBuilder.create()
                .property().name(SOURCE).label("Source provider").helpText("Alias the sign-in came through, for example aaf")
                .type(ProviderConfigProperty.STRING_TYPE).defaultValue("aaf").add()
                .property().name(TARGET).label("Target provider").helpText("Alias to hand it to, for example aaf-usyd")
                .type(ProviderConfigProperty.STRING_TYPE).defaultValue("aaf-usyd").add()
                .property().name(ATTRIBUTE).label("Imported attribute").helpText("User attribute the provider's mapper imports")
                .type(ProviderConfigProperty.STRING_TYPE).defaultValue("idp_schac_home_organization").add()
                .property().name(VALUE).label("Value").helpText("Hand over when the attribute has this value (case ignored)")
                .type(ProviderConfigProperty.STRING_TYPE).defaultValue("sydney.edu.au").add()
                .build();
    }

    @Override
    public void init(Config.Scope config) {
        // No server-wide configuration.
    }

    @Override
    public void postInit(KeycloakSessionFactory factory) {
        // Nothing to do.
    }

    @Override
    public void close() {
        // Nothing to release.
    }
}
