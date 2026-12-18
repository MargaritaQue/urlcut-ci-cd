package model;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class Url {
    private final User owner;
    private final String code;
    private final Instant expiresAt;
    private URI address;
    private int limit;
    private int clickCount;

    public Url(User owner, URI url, String code, int limit, int clickCount, Instant expiresAt) {
        this.owner = owner;
        this.address = url;
        this.code = code;
        this.limit = limit;
        this.clickCount = clickCount;
        this.expiresAt = expiresAt;
    }

    public Url(Url other) {
        this(other.owner, other.address, other.code, other.limit, other.clickCount, other.expiresAt);
    }

    public UUID getUserId() {
        return owner.getId();
    }

    public URI getUrl() {
        return address;
    }

    public void setUrl(URI url) {
        this.address = url;
    }

    public String getCode() {
        return code;
    }

    public int getLimit() {
        return limit;
    }

    public void setLimit(int limit) {
        if (limit < 1 || limit < clickCount) {
            throw new IllegalArgumentException("Уже совершено переходов: " + clickCount + ".");
        }
        this.limit = limit;
    }

    public int getClickCount() {
        return clickCount;
    }

    public void registerClick() {
        if (clickCount >= limit) {
            throw new IllegalArgumentException("Лимит переходов исчерпан.");
        }
        clickCount++;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof Url link)) {
            return false;
        }
        return limit == link.limit && clickCount == link.clickCount && Objects.equals(getUserId(), link.getUserId())
                && Objects.equals(getUrl(), link.getUrl()) && Objects.equals(code, link.code)
                && Objects.equals(expiresAt, link.expiresAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(getUserId(), getUrl(), code, limit, clickCount, getExpiresAt());
    }
}
