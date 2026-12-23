import com.sun.jdi.Bootstrap;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.connect.AttachingConnector;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Puts freshly compiled classes into a running client (started with -PnoirmSwap, see build.gradle), so a look can be tuned
 * without a restart:
 * <pre>./gradlew compileJava && java --add-modules jdk.jdi tools/dev/Swap.java build/classes/java/main [seconds]</pre>
 * It sends the classes written in the last {@code seconds} (default: since the last swap). Static fields keep their old values.
 */
public class Swap {
    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        Path stamp = Path.of("build/last-swap");
        FileTime since = args.length > 1 ? FileTime.fromMillis(System.currentTimeMillis() - Long.parseLong(args[1]) * 1000)
                : Files.exists(stamp) ? Files.getLastModifiedTime(stamp) : FileTime.fromMillis(0);
        FileTime now = FileTime.fromMillis(System.currentTimeMillis());
        List<Path> changed;
        try (var files = Files.walk(root)) {
            changed = files.filter(f -> f.toString().endsWith(".class") && newer(f, since)).toList();
        }
        AttachingConnector socket = Bootstrap.virtualMachineManager().attachingConnectors().stream()
                .filter(c -> c.transport().name().equals("dt_socket")).findFirst().orElseThrow();
        var to = socket.defaultArguments();
        to.get("hostname").setValue("127.0.0.1");
        to.get("port").setValue("5005");
        VirtualMachine vm = socket.attach(to);
        Map<ReferenceType, byte[]> classes = new HashMap<>();
        int waiting = 0;
        for (Path file : changed) {
            String name = root.relativize(file).toString().replace('/', '.').replaceAll("\\.class$", "");
            List<ReferenceType> loaded = vm.classesByName(name);
            if (loaded.isEmpty()) {
                waiting++; // the game loads it from the folder when it first needs it
            }
            for (ReferenceType type : loaded) {
                classes.put(type, Files.readAllBytes(file));
            }
        }
        vm.redefineClasses(classes);
        vm.dispose();
        Files.createDirectories(stamp.getParent());
        Files.writeString(stamp, "");
        Files.setLastModifiedTime(stamp, now);
        System.out.println("swapped " + classes.size() + " classes, " + waiting + " not loaded yet");
    }

    private static boolean newer(Path file, FileTime since) {
        try {
            return Files.getLastModifiedTime(file).compareTo(since) > 0;
        } catch (java.io.IOException e) {
            return false;
        }
    }
}
