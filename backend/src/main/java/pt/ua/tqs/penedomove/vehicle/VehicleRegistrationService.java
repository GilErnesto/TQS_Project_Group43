package pt.ua.tqs.penedomove.vehicle;

import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.organisation.ClientRepository;

@Service
class VehicleRegistrationService {

    private final VehicleRegistry registry;
    private final ClientRepository clients;

    VehicleRegistrationService(VehicleRegistry registry, ClientRepository clients) {
        this.registry= registry;
        this.clients= clients;
    }

    @Transactional
    RegisteredVehicle register(NewVehicle vehicle) {
        var code= vehicle.code().toUpperCase(Locale.ROOT);
        if (registry.codeTaken(code)) {
            throw new VehicleCodeTakenException();
        }
        var client= clients.findById(vehicle.clientId()).orElseThrow(() -> new InvalidVehicleException("Unknown client"));
        var hub= registry.lockHub(vehicle.hubCode()).orElseThrow(() -> new InvalidVehicleException("Unknown hub"));
        if (!hub.clientId().equals(client.id())) {
            throw new InvalidVehicleException("The hub belongs to another client");
        }
        if (hub.vehicles() >= hub.capacity()) {
            throw new HubFullException();
        }
        var registered= new RegisteredVehicle(code, vehicle.type(), vehicle.model().strip(), client.id(), hub.hubCode(),
                VehicleState.UNAVAILABLE, 0, null);
        try {
            registry.register(registered);
        } catch (DuplicateKeyException e) {
            throw new VehicleCodeTakenException();
        }
        return registered;
    }

    RegisteredVehicle vehicle(String code) {
        return registry.find(code.toUpperCase(Locale.ROOT)).orElseThrow(VehicleNotFoundException::new);
    }
}
