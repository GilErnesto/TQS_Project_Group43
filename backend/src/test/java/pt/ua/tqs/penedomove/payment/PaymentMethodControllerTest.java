package pt.ua.tqs.penedomove.payment;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(PaymentMethodController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "emma@a.com", roles= "USER")
class PaymentMethodControllerTest {

    private static final String URL= "/api/user/payment-method";
    private static final String CARD_JSON= """
            {"type":"CARD","cardNumber":"4242424242424242","expiryMonth":12,"expiryYear":2030,"cvc":"123"}""";
    private static final PaymentMethod VISA= new PaymentMethod("pm1", "a1", PaymentMethodType.CARD, "sim_pm_1",
            "Visa •••• 4242", Instant.parse("2026-12-04T10:00:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PaymentMethodService service;

    private static MockHttpServletRequestBuilder putJson(String json) {
        return put(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    @Test
    void getShowsTypeLabelAndCreationTimeOnly() throws Exception {
        given(service.current("emma@a.com")).willReturn(Optional.of(VISA));

        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"type":"CARD","label":"Visa •••• 4242","createdAt":"2026-12-04T10:00:00Z"}""", true));
    }

    @Test
    void getWithoutAMethodIsNotFound() throws Exception {
        given(service.current("emma@a.com")).willReturn(Optional.empty());

        mvc.perform(get(URL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("No payment method registered."));
    }

    @Test
    void putRegistersACardAndAnswersWithoutItsData() throws Exception {
        given(service.register("emma@a.com", new CardDetails("4242424242424242", 12, 2030, "123"))).willReturn(VISA);

        mvc.perform(putJson(CARD_JSON))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"type":"CARD","label":"Visa •••• 4242","createdAt":"2026-12-04T10:00:00Z"}""", true))
                .andExpect(content().string(not(containsString("4242424242424242"))));
    }

    @Test
    void putRegistersMbWay() throws Exception {
        var mbWay= new PaymentMethod("pm2", "a1", PaymentMethodType.MB_WAY, "sim_pm_2", "MB WAY •••• 000",
                Instant.parse("2026-12-04T10:00:00Z"));
        given(service.register("emma@a.com", new MbWayDetails("912345000"))).willReturn(mbWay);

        mvc.perform(putJson("""
                        {"type":"MB_WAY","phoneNumber":"912345000"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("MB_WAY"))
                .andExpect(jsonPath("$.label").value("MB WAY •••• 000"));
    }

    @Test
    void refusalByTheSandboxIsUnprocessable() throws Exception {
        given(service.register(any(), any())).willThrow(new PaymentMethodRefusedException(RefusalReason.CARD_DECLINED));

        mvc.perform(putJson(CARD_JSON))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("The card was declined by the payment sandbox."));
    }

    @Test
    void concurrentChangeIsAConflictWithAFixedMessage() throws Exception {
        given(service.register(any(), any())).willThrow(new PaymentMethodConflictException());

        mvc.perform(putJson(CARD_JSON))
                .andExpect(status().isConflict())
                .andExpect(content().json("""
                        {"message":"Your payment method was changed by another request at the same time. Try again."}""", true));
    }

    @Test
    void malformedCardIsABadRequestThatNeverReachesTheService() throws Exception {
        mvc.perform(putJson("""
                        {"type":"CARD","cardNumber":"4242424242424242","expiryMonth":13,"expiryYear":2030,"cvc":"123"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The expiry month must be between 1 and 12."));

        verify(service, never()).register(any(), any());
    }

    @Test
    void expiryMayBeSentAsTextOrAsNumbers() throws Exception {
        given(service.register("emma@a.com", new CardDetails("4242424242424242", 1, 2030, "123"))).willReturn(VISA);

        mvc.perform(putJson("""
                        {"type":"CARD","cardNumber":"4242424242424242","expiryMonth":"01","expiryYear":"2030","cvc":"123"}"""))
                .andExpect(status().isOk());
        mvc.perform(putJson("""
                        {"type":"CARD","cardNumber":"4242424242424242","expiryMonth":1,"expiryYear":2030,"cvc":"123"}"""))
                .andExpect(status().isOk());
    }

    @Test
    void expiryMonthThatIsNotANumberIsABadRequest() throws Exception {
        mvc.perform(putJson("""
                        {"type":"CARD","cardNumber":"4242424242424242","expiryMonth":"12/2030","expiryYear":2030,"cvc":"123"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The expiry month must be between 1 and 12."));
    }

    @Test
    void expiryYearThatIsNotANumberIsABadRequest() throws Exception {
        mvc.perform(putJson("""
                        {"type":"CARD","cardNumber":"4242424242424242","expiryMonth":12,"expiryYear":"20x0","cvc":"123"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The expiry year must have four digits."));
    }

    @Test
    void malformedJsonIsABadRequestWithAFixedMessage() throws Exception {
        mvc.perform(putJson("{\"type\":\"CARD\",,\"cardNumber\":\"4242424242424242\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"message\":\"The request body is not valid JSON.\"}", true));

        verify(service, never()).register(any(), any());
    }

    @Test
    void missingExpiryIsABadRequest() throws Exception {
        mvc.perform(putJson("""
                        {"type":"CARD","cardNumber":"4242424242424242","cvc":"123"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The expiry month and year are required."));
    }

    @Test
    void malformedMbWayNumberIsABadRequest() throws Exception {
        mvc.perform(putJson("""
                        {"type":"MB_WAY","phoneNumber":"812345678"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The MB WAY number must have 9 digits and start with 9."));
    }

    @ParameterizedTest
    @ValueSource(strings= {"WALLET", "PAYPAL"})
    void walletAndPaypalAreNotSupportedYet(String type) throws Exception {
        mvc.perform(putJson("{\"type\":\"%s\"}".formatted(type)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The payment method type " + type + " is not supported yet."));

        verify(service, never()).register(any(), any());
    }

    @Test
    void unknownTypeIsABadRequest() throws Exception {
        mvc.perform(putJson("{\"type\":\"BITCOIN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The payment method type must be CARD or MB_WAY."));
    }

    @Test
    void missingTypeIsABadRequest() throws Exception {
        mvc.perform(putJson("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The payment method type must be CARD or MB_WAY."));
    }

    @Test
    void deleteRemovesTheMethod() throws Exception {
        mvc.perform(delete(URL).with(csrf())).andExpect(status().isNoContent());

        verify(service).remove("emma@a.com");
    }

    @Test
    void deleteWithoutAMethodIsStillNoContent() throws Exception {
        willThrow(new AssertionError("not expected")).given(service).current(any());

        mvc.perform(delete(URL).with(csrf())).andExpect(status().isNoContent());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(putJson(CARD_JSON)).andExpect(status().isUnauthorized());
        mvc.perform(delete(URL).with(csrf())).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles= "ADMIN")
    void onlyUsersHaveAPaymentMethod() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isForbidden());
        mvc.perform(putJson(CARD_JSON)).andExpect(status().isForbidden());
        mvc.perform(delete(URL).with(csrf())).andExpect(status().isForbidden());
    }
}
