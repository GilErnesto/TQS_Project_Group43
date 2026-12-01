package pt.ua.tqs.penedomove.client;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.kpi.ExportFormat;
import pt.ua.tqs.penedomove.kpi.KpiExport;
import pt.ua.tqs.penedomove.kpi.KpiExportService;
import pt.ua.tqs.penedomove.kpi.KpiPeriod;
import pt.ua.tqs.penedomove.kpi.SlaPeriod;
import pt.ua.tqs.penedomove.kpi.SlaReport;
import pt.ua.tqs.penedomove.kpi.SlaService;
import pt.ua.tqs.penedomove.kpi.UsageKpiService;
import pt.ua.tqs.penedomove.kpi.UsageKpis;
import pt.ua.tqs.penedomove.resident.ResidentRequest;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.vehicle.Vehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleRepository;

@Service
class ClientBackofficeService {

    private final AccountRepository accounts;
    private final VehicleRepository vehicles;
    private final ResidentService residents;
    private final UsageKpiService kpis;
    private final SlaService sla;
    private final KpiExportService exports;

    ClientBackofficeService(
            AccountRepository accounts,
            VehicleRepository vehicles,
            ResidentService residents,
            UsageKpiService kpis,
            SlaService sla,
            KpiExportService exports) {
        this.accounts= accounts;
        this.vehicles= vehicles;
        this.residents= residents;
        this.kpis= kpis;
        this.sla= sla;
        this.exports= exports;
    }

    List<Vehicle> vehicles(String managerEmail) {
        return vehicles.findByClientId(organisationOf(managerEmail));
    }

    Vehicle vehicle(String managerEmail, String vehicleId) {
        var clientId= organisationOf(managerEmail);
        return vehicles.findById(vehicleId)
                .filter(vehicle -> clientId.equals(vehicle.clientId()))
                .orElseThrow(ResourceNotFoundException::new);
    }

    List<Account> users(String managerEmail) {
        var clientId= organisationOf(managerEmail);
        var users= new LinkedHashMap<String, Account>();
        accounts.findByClientId(clientId).forEach(account -> users.put(account.id(), account));
        for (var residentId : residents.approvedAccountIds(clientId)) {
            if (!users.containsKey(residentId)) {
                accounts.findById(residentId).ifPresent(account -> users.put(account.id(), account));
            }
        }
        return List.copyOf(users.values());
    }

    Account user(String managerEmail, String accountId) {
        var clientId= organisationOf(managerEmail);
        return accounts.findById(accountId)
                .filter(account -> clientId.equals(account.clientId()) || residents.isApprovedResident(account.id(), clientId))
                .orElseThrow(ResourceNotFoundException::new);
    }

    List<ResidentRequestView> residentRequests(String managerEmail) {
        return residents.requestsFor(organisationOf(managerEmail)).stream().map(this::view).toList();
    }

    ResidentRequestView approveResident(String managerEmail, String requestId) {
        return view(residents.approve(organisationOf(managerEmail), requestId));
    }

    ResidentRequestView rejectResident(String managerEmail, String requestId) {
        return view(residents.reject(organisationOf(managerEmail), requestId));
    }

    UsageKpis kpis(String managerEmail, KpiPeriod period, LocalDate date) {
        return kpis.usage(organisationOf(managerEmail), period, date);
    }

    SlaReport sla(String managerEmail, SlaPeriod period, LocalDate date) {
        return sla.report(organisationOf(managerEmail), period.kpiPeriod(), date);
    }

    KpiExport export(String managerEmail, KpiPeriod period, LocalDate date, ExportFormat format) {
        return exports.export(organisationOf(managerEmail), period, date, format);
    }

    private ResidentRequestView view(ResidentRequest request) {
        var requester= accounts.findById(request.accountId());
        return new ResidentRequestView(
                request.id(),
                request.accountId(),
                requester.map(Account::name).orElse(null),
                requester.map(Account::email).orElse(null),
                request.status(),
                request.requestedAt());
    }

    private String organisationOf(String managerEmail) {
        return accounts.findByEmail(managerEmail)
                .map(Account::clientId)
                .orElseThrow(() -> new AccessDeniedException("The account has no organisation"));
    }
}
