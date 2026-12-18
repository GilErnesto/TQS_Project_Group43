package pt.ua.tqs.penedomove.booking;

import io.github.pavelicii.allpairs4j.AllPairs;
import io.github.pavelicii.allpairs4j.Case;
import io.github.pavelicii.allpairs4j.Parameter;
import java.util.ArrayList;
import java.util.List;

final class BookingPairwiseCases {

    static final String PAYMENT= "payment";
    static final String DEBT= "debt";
    static final String OTHER_BOOKING= "otherBooking";
    static final String VEHICLE_STATE= "vehicleState";
    static final String BATTERY= "battery";
    static final String PROFILE= "profile";
    static final String START= "start";

    static final List<Parameter> PARAMETERS= List.of(
            new Parameter(PAYMENT, "METHOD", "NONE"),
            new Parameter(DEBT, "NONE", "UNPAID_FEE"),
            new Parameter(OTHER_BOOKING, "NONE", "ACTIVE"),
            new Parameter(VEHICLE_STATE, "AVAILABLE", "MAINTENANCE", "RESERVED"),
            new Parameter(BATTERY, "100", "20", "19"),
            new Parameter(PROFILE, "PERMITTED", "NOT_PERMITTED"),
            new Parameter(START, "NOW", "IN_2H", "PAST", "TOO_FAR"));

    private BookingPairwiseCases() {
    }

    static List<Case> pairwise() {
        return new AllPairs.AllPairsBuilder().withParameters(PARAMETERS).build().getGeneratedCases();
    }

    static long everyCombination() {
        return PARAMETERS.stream().mapToLong(List::size).reduce(1, (a, b) -> a * b);
    }

    static boolean isValid(Case testCase) {
        return faults(testCase).isEmpty();
    }

    static List<String> faults(Case testCase) {
        var faults= new ArrayList<String>();
        if (testCase.get(PAYMENT).equals("NONE")) {
            faults.add("Add a payment method before booking a vehicle.");
        }
        if (testCase.get(DEBT).equals("UNPAID_FEE")) {
            faults.add("You have a charge to pay. Pay it before booking or starting a trip.");
        }
        if (testCase.get(OTHER_BOOKING).equals("ACTIVE")) {
            faults.add("You already have an active booking or trip.");
        }
        if (!testCase.get(VEHICLE_STATE).equals("AVAILABLE")) {
            faults.add("The vehicle is not available. Someone else may have just booked it.");
        }
        if (testCase.get(BATTERY).equals("19")) {
            faults.add("The vehicle's battery is too low to book it.");
        }
        if (testCase.get(PROFILE).equals("NOT_PERMITTED")) {
            faults.add("Your profile cannot use this type of vehicle at this client.");
        }
        if (testCase.get(START).equals("PAST")) {
            faults.add("The start time cannot be in the past.");
        }
        if (testCase.get(START).equals("TOO_FAR")) {
            faults.add("A vehicle can be booked at most 24 hours in advance.");
        }
        return faults;
    }
}
