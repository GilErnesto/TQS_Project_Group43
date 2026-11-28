package pt.ua.tqs.penedomove.account;

import java.time.Instant;

record RoleChange(String accountId, Role from, Role to, String author, Instant at) {
}
