package pt.ua.tqs.penedomove.zone;

import tools.jackson.databind.JsonNode;

public record Zone(String id, String clientId, String name, JsonNode area) {
}
