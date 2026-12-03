package com.dulo.core.setup.port.in;

public interface GetSetupDefaultsUseCase {

    /**
     * The built-in roles, the features and the role mappings the setup starts from.
     *
     * @param setupToken the one-time setup token
     * @throws SetupCompletedException if the setup is done
     * @throws InvalidSetupTokenException if the token is wrong
     */
    SetupDefaults defaults(String setupToken);
}
