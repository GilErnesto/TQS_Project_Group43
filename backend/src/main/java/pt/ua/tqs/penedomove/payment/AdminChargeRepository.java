package pt.ua.tqs.penedomove.payment;

import java.util.List;

interface AdminChargeRepository {

    List<AdminCharge> list(ChargeStatus status);
}
