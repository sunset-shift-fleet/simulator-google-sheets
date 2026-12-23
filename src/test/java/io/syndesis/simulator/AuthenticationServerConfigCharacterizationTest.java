/*
 * Copyright (C) 2018 Red Hat, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.syndesis.simulator;

import java.util.Arrays;
import java.util.LinkedHashSet;

import io.syndesis.simulator.security.AuthenticationServerConfig;
import io.syndesis.simulator.security.SimulatorOAuthClientProperties;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.security.oauth2.provider.token.TokenStore;

/**
 * Characterization of AuthenticationServerConfig client and token store set-up.
 */
public class AuthenticationServerConfigCharacterizationTest {

    private static SimulatorOAuthClientProperties props() {
        SimulatorOAuthClientProperties props = new SimulatorOAuthClientProperties();
        props.setId("client");
        props.setSecret("secret");
        props.setAccessToken("access-token");
        props.setRefreshToken("refresh-token");
        props.setAccessTokenValiditySeconds(111);
        props.setRefreshTokenValiditySeconds(222);
        props.setScope(new LinkedHashSet<>(Arrays.asList("read")));
        props.setAuthorities(new LinkedHashSet<>(Arrays.asList("ROLE_CLIENT")));
        props.setAuthorizedGrantTypes(new LinkedHashSet<>(Arrays.asList("refresh_token")));
        return props;
    }

    @Test
    public void tokenStoreHoldsConfiguredTokens() {
        AuthenticationServerConfig config = new AuthenticationServerConfig(props(), null);
        TokenStore store = config.tokenStore();

        Assert.assertNotNull(store.readAccessToken("access-token"));
        Assert.assertEquals("access-token", store.readAccessToken("access-token").getValue());
        Assert.assertNotNull(store.readRefreshToken("refresh-token"));
        Assert.assertNull(store.readAccessToken("other"));
        Assert.assertEquals("client", store.readAuthentication("access-token").getOAuth2Request().getClientId());
        Assert.assertTrue(store.readAuthentication("access-token").getOAuth2Request().isApproved());
    }
}
