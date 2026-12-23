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

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

import com.consol.citrus.http.message.HttpMessageHeaders;
import com.consol.citrus.message.DefaultMessage;
import com.consol.citrus.message.Message;
import com.consol.citrus.simulator.scenario.Scenario;
import com.consol.citrus.simulator.scenario.SimulatorScenario;
import com.consol.citrus.simulator.scenario.Starter;
import io.syndesis.simulator.security.AuthenticationServerConfig;
import io.syndesis.simulator.security.ResourceServerConfig;
import io.syndesis.simulator.security.WebSecurityConfig;
import io.syndesis.simulator.sheets.mapper.GoogleSheetsScenarioMapperChain;
import io.syndesis.simulator.sheets.mapper.SpreadsheetIdScenarioMapper;
import io.syndesis.simulator.sheets.scenario.v4.custom.SolarSystemScenario;
import io.syndesis.simulator.sheets.scenario.v4.custom.TodoSheetScenario;
import io.syndesis.simulator.sheets.starter.SyndesisStarter;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.context.annotation.Configuration;

/**
 * Characterization of the mapper chain, custom scenarios, starter and security configuration classes.
 */
public class ChainAndScenarioCharacterizationTest {

    private static Message uri(String uri) {
        return new DefaultMessage().setHeader(HttpMessageHeaders.HTTP_REQUEST_URI, uri);
    }

    private static GoogleSheetsScenarioMapperChain chain(List<SimulatorScenario> scenarios,
            com.consol.citrus.simulator.scenario.mapper.ScenarioMapper... mappers) throws Exception {
        GoogleSheetsScenarioMapperChain chain = new GoogleSheetsScenarioMapperChain(mappers);
        Field f = GoogleSheetsScenarioMapperChain.class.getDeclaredField("scenarios");
        f.setAccessible(true);
        f.set(chain, scenarios);
        Field c = GoogleSheetsScenarioMapperChain.class.getDeclaredField("configuration");
        c.setAccessible(true);
        c.set(chain, new com.consol.citrus.simulator.config.SimulatorConfigurationProperties());
        chain.afterPropertiesSet();
        return chain;
    }

    @Test
    public void chainReturnsKeyOfMatchingScenario() throws Exception {
        GoogleSheetsScenarioMapperChain chain = chain(Arrays.<SimulatorScenario>asList(new TodoSheetScenario()),
                new SpreadsheetIdScenarioMapper());
        Assert.assertEquals("TodoList", chain.extractMappingKey(uri("/v4/spreadsheets/TodoList/values/A1")));
    }

    @Test
    public void chainSkipsMapperThatThrowsAndEmptyKeys() throws Exception {
        GoogleSheetsScenarioMapperChain chain = chain(Arrays.<SimulatorScenario>asList(new SolarSystemScenario()),
                m -> { throw new IllegalStateException("boom"); },
                m -> "",
                m -> null,
                m -> "NoSuchScenario",
                m -> SolarSystemScenario.SPREADSHEET_ID);
        String key = chain.extractMappingKey(uri("/whatever"));
        Assert.assertEquals(SolarSystemScenario.SPREADSHEET_ID, key);
    }

    @Test
    public void scenarioConstantsAndAnnotations() {
        Assert.assertEquals("TodoList", TodoSheetScenario.SPREADSHEET_ID);
        Assert.assertEquals(TodoSheetScenario.SPREADSHEET_ID, TodoSheetScenario.class.getAnnotation(Scenario.class).value());
        Assert.assertEquals(SolarSystemScenario.SPREADSHEET_ID, SolarSystemScenario.class.getAnnotation(Scenario.class).value());
    }

    @Test
    public void starterAnnotation() {
        Assert.assertEquals("SyndesisStarter", SyndesisStarter.class.getAnnotation(Starter.class).value());
    }

    @Test
    public void securityConfigsAreConfigurations() {
        Assert.assertNotNull(WebSecurityConfig.class.getAnnotation(Configuration.class));
        Assert.assertNotNull(ResourceServerConfig.class.getAnnotation(Configuration.class));
        Assert.assertNotNull(AuthenticationServerConfig.class.getAnnotation(Configuration.class));
        Assert.assertNotNull(new WebSecurityConfig());
        Assert.assertNotNull(new ResourceServerConfig());
    }
}
