from api import Api, emit
from fleet import HUBS

RIDER_DOMAIN= "demo.penedomove.pt"
TECHNICIAN_EMAIL= "tecnico@demo.penedomove.pt"
CARD= {"type": "CARD", "cardNumber": "4242424242424242", "expiryMonth": "12", "expiryYear": "2035", "cvc": "123"}
REPAIR_NOTES= "Reparação feita pelo técnico do simulador."
DAMAGE_CAUSE= "Desgaste simulado."


def message_of(body):
    return body.get("message") if isinstance(body, dict) else None


class HttpBackend:
    def __init__(self, api_url, password, log=emit):
        self._url= api_url
        self._password= password
        self._log= log
        self._riders= {}
        self._technician= Api(api_url, "technician", log)

    def register_riders(self, count):
        ready= []
        for number in range(1, count + 1):
            name= f"sim-rider-{number:02d}"
            email= f"{name}@{RIDER_DOMAIN}"
            api= Api(self._url, f"rider:{number:02d}", self._log)
            api.call("POST", "/api/accounts", {
                "name": f"Passageiro simulador {number:02d}", "email": email,
                "password": self._password, "acceptedTerms": True})
            status, _= api.call("POST", "/api/auth/login", {"email": email, "password": self._password})
            if status != 200:
                continue
            api.call("PUT", "/api/user/payment-method", CARD)
            self._riders[name]= api
            self._clean_up(name)
            ready.append(name)
        return ready

    def _clean_up(self, rider):
        api= self._riders[rider]
        if api.call("GET", "/api/user/trips/current")[0] == 200:
            for hub, _ in HUBS:
                if api.call("POST", "/api/user/trips/current/end", {"hubCode": hub})[0] == 200:
                    break
        self.pay_open_charges(rider)

    def login_technician(self):
        status, _= self._technician.call(
            "POST", "/api/auth/login", {"email": TECHNICIAN_EMAIL, "password": self._password})
        return status == 200

    def start_trip(self, rider, hub, vehicle):
        status, body= self._riders[rider].call("POST", "/api/user/trips", {"hubCode": hub, "vehicleCode": vehicle})
        return status, message_of(body)

    def end_trip(self, rider, hub):
        status, body= self._riders[rider].call("POST", "/api/user/trips/current/end", {"hubCode": hub})
        return status, message_of(body)

    def report_fault(self, rider, code, severity):
        status, _= self._riders[rider].call("POST", "/api/user/faults", {"faultCode": code, "severity": severity})
        return status

    def pay_open_charges(self, rider):
        api= self._riders[rider]
        status, charges= api.call("GET", "/api/user/charges")
        paid= 0
        for charge in charges if status == 200 and isinstance(charges, list) else []:
            if api.call("POST", f"/api/user/charges/{charge['id']}/pay")[0] == 200:
                paid += 1
        return paid

    def open_alerts(self):
        return self._list("/api/technician/alerts")

    def open_tickets(self):
        return self._list("/api/technician/tickets")

    def open_ticket(self, alert_id, severity):
        return self._technician.call("POST", f"/api/technician/alerts/{alert_id}/ticket", {"severity": severity})

    def take_ticket(self, ticket_id):
        return self._technician.call("POST", f"/api/technician/tickets/{ticket_id}/assign-to-me")[0]

    def close_ticket(self, ticket_id):
        return self._technician.call(
            "POST", f"/api/technician/tickets/{ticket_id}/close",
            {"repairNotes": REPAIR_NOTES, "damageCause": DAMAGE_CAUSE})

    def _list(self, path):
        status, body= self._technician.call("GET", path)
        return body if status == 200 and isinstance(body, list) else []
