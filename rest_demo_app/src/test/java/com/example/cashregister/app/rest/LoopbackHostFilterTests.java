package com.example.cashregister.app.rest;

import jakarta.servlet.Filter;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.filter.FormContentFilter;

import java.util.Map;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests of {@link LoopbackHostFilter}, through MockMvc, which runs the application's filters: the host of a request
 * is the one in its URL, e.g. {@code attacker.example} for {@code http://attacker.example/api/change}, as the
 * {@code Host} header gives it to a real server.
 */
@SpringBootTest(classes = RestApplication.class)
@AutoConfigureMockMvc
public class LoopbackHostFilterTests {
    /**
     * Runs requests through the application's filters and controllers, without a server.
     */
    @Autowired
    private MockMvc mockMvc;

    /**
     * The application's context, for its filters.
     */
    @Autowired
    private ApplicationContext applicationContext;

    /**
     * A request for another host, as a DNS rebinding page sends it, is answered 403 with problem details, before the
     * controller runs: even a body that would be a 400 gets the 403.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void otherHost_forbidden_test() throws Exception {
        this.mockMvc
                .perform(post("http://attacker.example/api/change")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("not json"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json(LoopbackHostFilter.FORBIDDEN_BODY, JsonCompareMode.STRICT))
                ;
    }

    /**
     * The loopback names pass, in any case, e.g. {@code LOCALHOST}, {@code 127.0.0.1} and {@code [::1]}: the OpenAPI
     * description ({@code /v3/api-docs}) is served for each.
     *
     * @param host The host of the request's URL.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @ParameterizedTest
    @ValueSource(strings = {"LOCALHOST", "localhost", "127.0.0.1", "[::1]"})
    public void loopbackHosts_allowed_test(final String host) throws Exception {
        this.mockMvc
                .perform(get("http://" + host + "/v3/api-docs"))
                .andExpect(status().isOk())
                ;
    }

    /**
     * The filter sorts before, or with, every other filter of the application, so no filter reads a request this one
     * refuses; and Spring's form filter, which would read a whole form body into memory, is not there at all.
     * <p>
     * How the order is checked: Spring Boot registers {@link Filter} beans in the order
     * {@link AnnotationAwareOrderComparator} gives, so this filter must not sort after any other. Some of Spring
     * Boot's filters, e.g. the character encoding filter, share the highest precedence; they do not read the body.
     */
    @Test
    public void filter_sortsFirstOrTied_andNoFormFilter_test() {
        final LoopbackHostFilter hostFilter = this.applicationContext.getBean(LoopbackHostFilter.class);
        final Map<String, Filter> filters = this.applicationContext.getBeansOfType(Filter.class);
        for (final Filter filter : filters.values()) {
            final int comparison = AnnotationAwareOrderComparator.INSTANCE.compare(hostFilter, filter);
            MatcherAssert.assertThat(filter.getClass().getName(), comparison, lessThanOrEqualTo(0));
        }
        final boolean hasFormFilter = filters
                .values()
                .stream()
                .anyMatch((final Filter filter) -> {
                    return filter instanceof FormContentFilter;
                })
                ;
        MatcherAssert.assertThat(hasFormFilter, is(false));
    }
}
