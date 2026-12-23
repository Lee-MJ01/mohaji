package com.ssafy.bu0305.external;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ssafy.bu0305.exception.ExternalApiException;

class EvChargerClientTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final EvChargerClient client = new EvChargerClient(builder.build());

    private static String page(int total, String statId) {
        return "{\"totalCount\":" + total + ",\"items\":{\"item\":[{\"statId\":\"" + statId + "\",\"unknown\":1}]}}";
    }

    /** 9,999건이 넘는 시군구도 빠짐없이 받는다 */
    @Test
    void fetch_readsEveryPage() {
        server.expect(requestTo(containsString("pageNo=1&"))).andRespond(withSuccess(page(15206, "A"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("pageNo=2&"))).andRespond(withSuccess(page(15206, "B"), MediaType.APPLICATION_JSON));

        assertEquals(List.of("A", "B"), client.fetch("41460", "k").stream().map(c -> c.statId()).toList());
        server.verify();
    }

    @Test
    void fetch_emptyItems_isEmptyList() {
        server.expect(requestTo(containsString("zcode=11&zscode=11110"))).andRespond(
                withSuccess("{\"totalCount\":0,\"items\":\"\"}", MediaType.APPLICATION_JSON));
        assertEquals(0, client.fetch("11110", "k").size());
    }

    @Test
    void fetch_serverError_isExternalApiException() {
        server.expect(requestTo(containsString("11110"))).andRespond(withServerError());
        assertThrows(ExternalApiException.class, () -> client.fetch("11110", "k"));
    }

    /** 키 오류 때 오는 XML */
    @Test
    void fetch_xml_isExternalApiException() {
        server.expect(requestTo(containsString("11110"))).andRespond(withSuccess("<err/>", MediaType.TEXT_XML));
        assertThrows(ExternalApiException.class, () -> client.fetch("11110", "k"));
    }
}
