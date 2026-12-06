package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentMethodDetailsTest {

    private static final String NUMBER= "4242424242424242";

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings= {"42424242424", "42424242424242424242", "4242 4242 4242 4242", "4242-4242-4242-424x"})
    void cardNumberMustHaveTwelveToNineteenDigits(String number) {
        assertThatThrownBy(() -> new CardDetails(number, 12, 2030, "123"))
                .isInstanceOf(InvalidPaymentMethodException.class)
                .hasMessage("The card number must have 12 to 19 digits.");
    }

    @ParameterizedTest
    @ValueSource(ints= {0, 13})
    void expiryMonthMustBeBetweenOneAndTwelve(int month) {
        assertThatThrownBy(() -> new CardDetails(NUMBER, month, 2030, "123"))
                .isInstanceOf(InvalidPaymentMethodException.class)
                .hasMessage("The expiry month must be between 1 and 12.");
    }

    @ParameterizedTest
    @ValueSource(ints= {30, 999, 10000})
    void expiryYearMustHaveFourDigits(int year) {
        assertThatThrownBy(() -> new CardDetails(NUMBER, 12, year, "123"))
                .isInstanceOf(InvalidPaymentMethodException.class)
                .hasMessage("The expiry year must have four digits.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings= {"12", "12345", "12a"})
    void cvcMustHaveThreeOrFourDigits(String cvc) {
        assertThatThrownBy(() -> new CardDetails(NUMBER, 12, 2030, cvc))
                .isInstanceOf(InvalidPaymentMethodException.class)
                .hasMessage("The CVC must have 3 or 4 digits.");
    }

    @Test
    void wellFormedCardIsAccepted() {
        assertThat(new CardDetails(NUMBER, 1, 2030, "1234").type()).isEqualTo(PaymentMethodType.CARD);
    }

    @Test
    void cardToStringHidesTheNumberExpiryAndCvc() {
        var text= new CardDetails(NUMBER, 7, 2031, "987").toString();

        assertThat(text).doesNotContain(NUMBER, "987", "2031", "424242").contains("4242");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings= {"812345678", "91234567", "9123456789", "+351912345678", "91234567x"})
    void mbWayNeedsAPortugueseMobileNumber(String phone) {
        assertThatThrownBy(() -> new MbWayDetails(phone))
                .isInstanceOf(InvalidPaymentMethodException.class)
                .hasMessage("The MB WAY number must have 9 digits and start with 9.");
    }

    @Test
    void wellFormedMbWayNumberIsAccepted() {
        assertThat(new MbWayDetails("912345678").type()).isEqualTo(PaymentMethodType.MB_WAY);
    }

    @Test
    void mbWayToStringHidesThePhoneNumber() {
        assertThat(new MbWayDetails("912345678").toString()).doesNotContain("912345678", "91234").contains("678");
    }
}
