package pt.ua.tqs.penedomove.mail;

import java.util.regex.Pattern;

record SentEmailResponse(String to, String subject, String body, String link) {

    private static final Pattern LINK= Pattern.compile("https?://\\S+");

    static SentEmailResponse of(Email email) {
        var matcher= LINK.matcher(email.body());
        return new SentEmailResponse(email.to(), email.subject(), email.body(), matcher.find() ? matcher.group() : null);
    }
}
