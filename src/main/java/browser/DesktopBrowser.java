package browser;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.function.Consumer;

public class DesktopBrowser implements Consumer<URI> {
    @Override
    public void accept(URI uri) {
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            throw new IllegalStateException("Браузер недоступен. Запустите программу в графической сессии.");
        }
        try {
            Desktop.getDesktop().browse(uri);
        } catch (IOException | SecurityException e) {
            throw new IllegalStateException("Браузер не открыл адрес. Переход не засчитан.", e);
        }
    }
}
