package exception;

public class ExpiredLinkException extends IllegalArgumentException {
    public ExpiredLinkException() {
        super("Срок действия ссылки истёк.");
    }
}
