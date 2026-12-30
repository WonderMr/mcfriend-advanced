package net.donila.friend.alive.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** Keeps a cat's memory in one readable file inside the world folder. Nothing here leaves the computer. */
public final class MemoryFile {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path file;

    public MemoryFile(Path folder, String cat) {
        this.file = folder.resolve(cat + ".json");
    }

    /** A damaged file is set aside, not overwritten, and the cat starts afresh. */
    public Memory load(long seed) throws IOException {
        if (!Files.exists(file)) return new Memory(seed);
        try {
            Memory memory = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Memory.class);
            if (memory != null && memory.format() == Memory.FORMAT) return memory.awake();
        } catch (JsonParseException | CharacterCodingException damaged) {
            // Falls through to the copy below: the reason is in the file itself.
        }
        Files.move(file, beside(".broken"), StandardCopyOption.REPLACE_EXISTING);
        return new Memory(seed);
    }

    public void save(Memory memory) throws IOException {
        if (!memory.isDirty()) return;
        Files.createDirectories(file.getParent());
        Path fresh = beside(".tmp");
        Files.writeString(fresh, GSON.toJson(memory), StandardCharsets.UTF_8);
        try {
            Files.move(fresh, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException plain) {
            Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
        }
        memory.saved();
    }

    public void erase() throws IOException {
        Files.deleteIfExists(file);
        Files.deleteIfExists(beside(".broken"));
        Files.deleteIfExists(beside(".tmp"));
    }

    private Path beside(String ending) {
        return file.resolveSibling(file.getFileName() + ending);
    }

    /** The whole memory in plain words, for the player and the parents. */
    public static List<String> view(Memory memory, String who, Lang lang) {
        List<String> lines = new ArrayList<>();
        lines.add(lang.pick("С твоих слов:", "What you told me:", "Lo que me contaste:"));
        memory.facts().about(who, Facts.Status.TOLD).forEach(fact -> lines.add("  " + fact.text()));
        memory.promises().open(who).forEach(promise -> lines.add("  " + promise.words()));
        lines.add(lang.pick("Мне кажется (это догадки):", "What I suppose (only guesses):", "Lo que supongo (solo conjeturas):"));
        memory.habits().forEach(habit -> lines.add("  " + Answers.habit(habit, lang)));
        lines.add(lang.pick("Что было:", "What happened:", "Lo que pasó:"));
        memory.journal().all().forEach(event -> lines.add("  " + lang.pick("день ", "day ", "día ") + event.at().day() + ", "
            + event.at().part().say(lang) + ": " + event.say(who, lang)));
        return lines;
    }
}
