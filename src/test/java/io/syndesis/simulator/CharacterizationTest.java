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

import com.consol.citrus.context.TestContext;
import com.consol.citrus.http.message.HttpMessageHeaders;
import com.consol.citrus.message.DefaultMessage;
import com.consol.citrus.message.Message;
import com.consol.citrus.simulator.scenario.Scenario;
import io.syndesis.simulator.sheets.mapper.GoogleSheetsScenarioMapperChain;
import io.syndesis.simulator.sheets.mapper.SpreadsheetIdScenarioMapper;
import io.syndesis.simulator.sheets.scenario.DefaultScenario;
import io.syndesis.simulator.util.VariableHelper;
import org.junit.Assert;
import org.junit.Test;

/**
 * Characterization tests recording current behavior.
 */
public class CharacterizationTest {

    private static Message uri(String uri) {
        return new DefaultMessage().setHeader(HttpMessageHeaders.HTTP_REQUEST_URI, uri);
    }

    private static Message query(String params) {
        return new DefaultMessage().setHeader(HttpMessageHeaders.HTTP_QUERY_PARAMS, params);
    }

    @Test
    public void variablesEnumValues() {
        Assert.assertEquals("majorDimension", VariableHelper.Variables.MAJOR_DIMENSION.value());
        Assert.assertEquals("sheet", VariableHelper.Variables.SHEET.value());
    }

    @Test
    public void defaultVariablesSetFromUri() {
        TestContext context = new TestContext();
        VariableHelper.createVariablesFromUri(uri("/v4/spreadsheets/abc"), context);
        Assert.assertEquals("abc", context.getVariable("spreadsheetId"));
        Assert.assertEquals("Sheet1", context.getVariable("sheet"));
        Assert.assertEquals("ROWS", context.getVariable("majorDimension"));
    }

    @Test
    public void valuesUriWithoutSheet() {
        TestContext context = new TestContext();
        VariableHelper.createVariablesFromUri(uri("/v4/spreadsheets/abc/values/A1:B2:clear"), context);
        Assert.assertEquals("abc", context.getVariable("spreadsheetId"));
        Assert.assertEquals("A1:B2", context.getVariable("range"));
        Assert.assertEquals("Sheet1", context.getVariable("sheet"));
    }

    @Test
    public void queryParamsRangeWithSheet() {
        TestContext context = new TestContext();
        VariableHelper.createVariablesFromQueryParams(query("ranges=Foo!A1:B2,majorDimension=COLUMNS"), context);
        Assert.assertEquals("Foo", context.getVariable("sheet"));
        Assert.assertEquals("A1:B2", context.getVariable("range"));
        Assert.assertEquals("Foo!A1:B2", context.getVariable("ranges"));
        Assert.assertEquals("COLUMNS", context.getVariable("majorDimension"));
    }

    @Test
    public void queryParamsKeyWithoutValue() {
        TestContext context = new TestContext();
        VariableHelper.createVariablesFromQueryParams(query("flag,key=value"), context);
        Assert.assertEquals("value", context.getVariable("key"));
        Assert.assertFalse(context.getVariables().containsKey("sheet"));
    }

    @Test
    public void queryParamsDuplicateKeyFails() {
        try {
            VariableHelper.createVariablesFromQueryParams(query("a=1,a=2"), new TestContext());
            Assert.fail("expected IllegalStateException");
        } catch (IllegalStateException expected) {
            // current behavior: duplicate keys are not tolerated
        }
    }

    @Test
    public void requestVariablesCombineQueryAndUri() {
        TestContext context = new TestContext();
        Message message = new DefaultMessage()
                .setHeader(HttpMessageHeaders.HTTP_QUERY_PARAMS, "majorDimension=COLUMNS")
                .setHeader(HttpMessageHeaders.HTTP_REQUEST_URI, "/v4/spreadsheets/xyz");
        VariableHelper.createVariablesFromRequest(message, context);
        Assert.assertEquals("xyz", context.getVariable("spreadsheetId"));
        Assert.assertEquals("COLUMNS", context.getVariable("majorDimension"));
        Assert.assertEquals("Sheet1", context.getVariable("sheet"));
    }

    @Test
    public void spreadsheetIdMapper() {
        SpreadsheetIdScenarioMapper mapper = new SpreadsheetIdScenarioMapper();
        Assert.assertEquals("abc", mapper.extractMappingKey(uri("/v4/spreadsheets/abc/values/A1")));
        Assert.assertEquals("", mapper.extractMappingKey(new DefaultMessage()));
        Assert.assertEquals("", mapper.extractMappingKey(uri("/other")));
    }

    @Test
    public void defaultScenarioAnnotation() {
        Scenario scenario = DefaultScenario.class.getAnnotation(Scenario.class);
        Assert.assertEquals("UnsupportedOperation", scenario.value());
    }

    @Test
    public void mapperChainConstructs() {
        Assert.assertNotNull(new GoogleSheetsScenarioMapperChain(new SpreadsheetIdScenarioMapper()));
    }
}
