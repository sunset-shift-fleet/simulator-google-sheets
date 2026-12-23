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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;
import javax.servlet.FilterChain;
import javax.servlet.ReadListener;
import javax.servlet.ServletException;
import javax.servlet.ServletInputStream;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.consol.citrus.http.message.HttpMessage;
import com.consol.citrus.message.Message;
import com.consol.citrus.simulator.http.SimulatorRestConfigurationProperties;
import io.syndesis.simulator.filter.GzipServletFilter;
import io.syndesis.simulator.security.SimulatorOAuthClientProperties;
import io.syndesis.simulator.sheets.scenario.v4.AppendSheetValues;
import io.syndesis.simulator.sheets.scenario.v4.BatchGetSheetValues;
import io.syndesis.simulator.sheets.scenario.v4.ClearSheetValues;
import io.syndesis.simulator.sheets.scenario.v4.CreateSpreadsheet;
import io.syndesis.simulator.sheets.scenario.v4.GetSheetValues;
import io.syndesis.simulator.sheets.scenario.v4.GetSpreadsheet;
import io.syndesis.simulator.sheets.scenario.v4.UpdateSheetValues;
import com.consol.citrus.simulator.scenario.Scenario;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

/**
 * Characterization tests for simulator wiring, filter and configuration classes.
 */
public class CoverageCharacterizationTest {

    @Test
    public void oauthClientPropertiesDefaultsAndAccessors() {
        SimulatorOAuthClientProperties props = new SimulatorOAuthClientProperties();
        Assert.assertNull(props.getId());
        Assert.assertNull(props.getSecret());
        Assert.assertNull(props.getScope());
        Assert.assertNull(props.getAuthorities());
        Assert.assertNull(props.getAuthorizedGrantTypes());
        Assert.assertNull(props.getAccessToken());
        Assert.assertNull(props.getRefreshToken());
        Assert.assertEquals(0, props.getAccessTokenValiditySeconds());
        Assert.assertEquals(0, props.getRefreshTokenValiditySeconds());

        props.setId("id");
        props.setSecret("s");
        props.setAccessToken("at");
        props.setRefreshToken("rt");
        props.setAccessTokenValiditySeconds(10);
        props.setRefreshTokenValiditySeconds(20);
        props.setScope(new HashSet<>(Arrays.asList("a")));
        props.setAuthorities(new HashSet<>(Arrays.asList("b")));
        props.setAuthorizedGrantTypes(new HashSet<>(Arrays.asList("c")));

        Assert.assertEquals("id", props.getId());
        Assert.assertEquals("s", props.getSecret());
        Assert.assertEquals("at", props.getAccessToken());
        Assert.assertEquals("rt", props.getRefreshToken());
        Assert.assertEquals(10, props.getAccessTokenValiditySeconds());
        Assert.assertEquals(20, props.getRefreshTokenValiditySeconds());
        Assert.assertEquals(new HashSet<>(Arrays.asList("a")), props.getScope());
        Assert.assertEquals(new HashSet<>(Arrays.asList("b")), props.getAuthorities());
        Assert.assertEquals(new HashSet<>(Arrays.asList("c")), props.getAuthorizedGrantTypes());
    }

    @Test
    public void simulatorUrlMappingAndFallback() {
        GoogleSheetsSimulator simulator = new GoogleSheetsSimulator();
        Assert.assertEquals("/v4/spreadsheets/**", simulator.urlMapping(new SimulatorRestConfigurationProperties()));
        Assert.assertNotNull(simulator.scenarioMapper());

        Message response = simulator.fallbackEndpointAdapter().handleMessage(new HttpMessage());
        Assert.assertTrue(response instanceof HttpMessage);
        Assert.assertEquals("500", String.valueOf(((HttpMessage) response).getStatusCode().value()));
    }

    @Test
    public void configCreatesFilterRegistrations() {
        GoogleSheetsSimulatorConfig config = new GoogleSheetsSimulatorConfig();
        SimulatorRestConfigurationProperties props = new SimulatorRestConfigurationProperties();
        Assert.assertNotNull(config.requestCachingServletFilter(props));
        Assert.assertTrue(config.gzipServletFilter(props).getFilter() instanceof GzipServletFilter);
    }

    @Test
    public void scenarioAnnotations() {
        assertScenario(AppendSheetValues.class, "AppendSheetValues", "/v4/spreadsheets/{spreadsheetId}/values/{range}:append", RequestMethod.POST);
        assertScenario(BatchGetSheetValues.class, "BatchGetSheetValues", "/v4/spreadsheets/{spreadsheetId}/values:batchGet", RequestMethod.GET);
        assertScenario(ClearSheetValues.class, "ClearSheetValues", "/v4/spreadsheets/{spreadsheetId}/values/{range}:clear", RequestMethod.POST);
        assertScenario(CreateSpreadsheet.class, "CreateSpreadsheet", "/v4/spreadsheets", RequestMethod.POST);
        assertScenario(GetSheetValues.class, "GetSheetValues", "/v4/spreadsheets/{spreadsheetId}/values/{range}", RequestMethod.GET);
        assertScenario(GetSpreadsheet.class, "GetSpreadsheet", "/v4/spreadsheets/{spreadsheetId}", RequestMethod.GET);
        assertScenario(UpdateSheetValues.class, "UpdateSheetValues", "/v4/spreadsheets/{spreadsheetId}/values/{range}", RequestMethod.PUT);
    }

    private static void assertScenario(Class<?> type, String name, String path, RequestMethod method) {
        Assert.assertEquals(name, type.getAnnotation(Scenario.class).value());
        RequestMapping mapping = type.getAnnotation(RequestMapping.class);
        Assert.assertEquals(Arrays.asList(path), Arrays.asList(mapping.value()));
        Assert.assertEquals(Arrays.asList(method), Arrays.asList(mapping.method()));
    }

    // ---- gzip filter -------------------------------------------------------------------

    private static class BytesInput extends ServletInputStream {
        private final ByteArrayInputStream in;

        BytesInput(byte[] bytes) {
            in = new ByteArrayInputStream(bytes);
        }

        @Override
        public boolean isFinished() {
            return in.available() == 0;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setReadListener(ReadListener readListener) {
        }

        @Override
        public int read() {
            return in.read();
        }
    }

    private static HttpServletRequest request(final Map<String, String> headers, final byte[] body) {
        final Map<String, Object> attributes = new HashMap<>();
        return (HttpServletRequest) Proxy.newProxyInstance(CoverageCharacterizationTest.class.getClassLoader(),
                new Class<?>[] {HttpServletRequest.class}, new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        switch (method.getName()) {
                            case "getHeader":
                                return headers.get(args[0]);
                            case "getInputStream":
                                return new BytesInput(body);
                            case "getAttribute":
                                return attributes.get(args[0]);
                            case "setAttribute":
                                attributes.put((String) args[0], args[1]);
                                return null;
                            case "removeAttribute":
                                attributes.remove(args[0]);
                                return null;
                            default:
                                Class<?> rt = method.getReturnType();
                                if (rt == boolean.class) {
                                    return false;
                                }
                                if (rt == int.class) {
                                    return 0;
                                }
                                if (rt == long.class) {
                                    return 0L;
                                }
                                return null;
                        }
                    }
                });
    }

    private static HttpServletResponse response() {
        return (HttpServletResponse) Proxy.newProxyInstance(CoverageCharacterizationTest.class.getClassLoader(),
                new Class<?>[] {HttpServletResponse.class}, new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        return null;
                    }
                });
    }

    private static byte[] gzip(String text) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        GZIPOutputStream gz = new GZIPOutputStream(out);
        gz.write(text.getBytes("UTF-8"));
        gz.close();
        return out.toByteArray();
    }

    private static String drain(ServletInputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[64];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toString("UTF-8");
    }

    private static class CapturingChain implements FilterChain {
        final AtomicReference<ServletRequest> request = new AtomicReference<>();
        final AtomicReference<ServletResponse> response = new AtomicReference<>();

        @Override
        public void doFilter(ServletRequest req, ServletResponse res) {
            request.set(req);
            response.set(res);
        }
    }

    @Test
    public void gzipRequestBodyIsDecompressed() throws IOException, ServletException {
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Encoding", "gzip");
        CapturingChain chain = new CapturingChain();
        HttpServletResponse res = response();

        new GzipServletFilter().doFilter(request(headers, gzip("hello gzip")), res, chain);

        Assert.assertSame(res, chain.response.get());
        ServletInputStream in = chain.request.get().getInputStream();
        Assert.assertTrue(in.isReady());
        Assert.assertFalse(in.isFinished());
        Assert.assertEquals("hello gzip", drain(in));
    }

    @Test
    public void gzipRequestWithPlainBodyFallsBackToRawStream() throws IOException, ServletException {
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Encoding", "gzip");
        CapturingChain chain = new CapturingChain();

        new GzipServletFilter().doFilter(request(headers, "plain".getBytes("UTF-8")), response(), chain);

        Assert.assertEquals("plain", drain(chain.request.get().getInputStream()));
    }

    @Test
    public void gzipInputStreamRejectsReadListener() throws IOException, ServletException {
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Encoding", "gzip");
        CapturingChain chain = new CapturingChain();
        new GzipServletFilter().doFilter(request(headers, gzip("x")), response(), chain);

        ServletInputStream in = chain.request.get().getInputStream();
        try {
            in.setReadListener(null);
            Assert.fail("expected UnsupportedOperationException");
        } catch (UnsupportedOperationException expected) {
            Assert.assertEquals("Unsupported operation", expected.getMessage());
        }
        Assert.assertEquals('x', in.read());
        Assert.assertEquals(-1, in.read());
    }

    @Test
    public void noEncodingHeadersPassRequestAndResponseThrough() throws IOException, ServletException {
        CapturingChain chain = new CapturingChain();
        HttpServletRequest req = request(new HashMap<String, String>(), new byte[0]);
        HttpServletResponse res = response();

        new GzipServletFilter().doFilter(req, res, chain);

        Assert.assertSame(req, chain.request.get());
        Assert.assertSame(res, chain.response.get());
    }
}
