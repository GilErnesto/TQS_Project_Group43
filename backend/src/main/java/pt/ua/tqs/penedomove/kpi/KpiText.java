package pt.ua.tqs.penedomove.kpi;

import java.math.BigDecimal;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

final class KpiText {

    private KpiText() {
    }

    static String number(Double value) {
        return value == null ? "" : BigDecimal.valueOf(value).toPlainString().replace('.', ',');
    }

    static String period(KpiPeriod period) {
        return switch (period) {
            case DAY -> "Dia";
            case WEEK -> "Semana";
            case MONTH -> "Mês";
        };
    }

    static String vehicleType(VehicleType type) {
        return switch (type) {
            case E_BIKE -> "Bicicleta elétrica";
            case E_SCOOTER -> "Trotinete elétrica";
        };
    }

    static String yesNo(boolean value) {
        return value ? "sim" : "não";
    }
}
