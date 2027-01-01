import com.halcyon.client.PackedMesh;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/** The creatures' .hmdl files for the jar, packed by com.halcyon.client.PackedMesh into .hpm files. The .hmdl files in the repository stay as they are. */
@CacheableTask
public abstract class ShrinkModels extends DefaultTask {
    @InputDirectory @PathSensitive(PathSensitivity.RELATIVE) public abstract DirectoryProperty getModels();
    @OutputDirectory public abstract DirectoryProperty getInto();

    @TaskAction
    public void shrink() throws Exception {
        File[] from = getModels().get().getAsFile().listFiles();
        File to = new File(getInto().get().getAsFile(), "assets/halcyon/creature");
        Files.createDirectories(to.toPath());
        for (File old : to.listFiles()) Files.delete(old.toPath());
        long[] is = Arrays.stream(from).parallel().mapToLong(file -> {
            try {
                byte[] out = Files.readAllBytes(file.toPath());
                String name = file.getName();
                if (name.endsWith(".hmdl")) {
                    out = PackedMesh.pack(out);
                    PackedMesh.unpack(out); // better now than in the game
                    name = name.replaceAll("hmdl$", "hpm");
                }
                Files.write(new File(to, name).toPath(), out);
                return out.length;
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }).toArray();
        getLogger().lifecycle("Creature models: {} MB made into {} MB", Arrays.stream(from).mapToLong(File::length).sum() / 1000000, Arrays.stream(is).sum() / 1000000);
    }
}
