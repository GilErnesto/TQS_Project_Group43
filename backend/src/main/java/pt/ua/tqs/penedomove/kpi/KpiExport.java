package pt.ua.tqs.penedomove.kpi;

import java.util.Arrays;
import java.util.Objects;

public record KpiExport(String filename, String contentType, byte[] content) {

    @Override
    public boolean equals(Object other) {
        return other instanceof KpiExport that
                && Objects.equals(filename, that.filename)
                && Objects.equals(contentType, that.contentType)
                && Arrays.equals(content, that.content);
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hash(filename, contentType) + Arrays.hashCode(content);
    }

    @Override
    public String toString() {
        return "KpiExport[filename=" + filename + ", contentType=" + contentType + ", content=" + content.length + " bytes]";
    }
}
