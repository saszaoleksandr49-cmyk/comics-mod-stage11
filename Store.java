package dev.comics.core;

import dev.comics.core.Model.Page;
import dev.comics.core.Model.Panel;
import dev.comics.core.Model.Project;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

public final class Store {
    public enum Sort { OLD_FIRST, NEW_FIRST, ALPHABET, LAST_EDITED }

    private final Path dir;
    public final List<Project> projects = new ArrayList<>();
    public final List<String> broken = new ArrayList<>();

    public Store(Path dir) throws IOException {
        this.dir = dir;
        Files.createDirectories(dir);
        try (Stream<Path> files = Files.list(dir)) {
            for (Path f : files.filter(f -> f.toString().endsWith(".comic")).toList()) {
                try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(f)))) {
                    if (in.readInt() != 1) throw new IOException("version");
                    Project p = new Project();
                    p.id = f.getFileName().toString().replace(".comic", "");
                    p.name = in.readUTF();
                    p.created = in.readLong();
                    p.edited = in.readLong();
                    for (int n = in.readInt(); n > 0; n--) p.pages.add(readPage(in));
                    projects.add(p);
                } catch (IOException e) {
                    broken.add(f.getFileName().toString());
                }
            }
        }
    }

    public boolean nameTaken(String name) {
        return projects.stream().anyMatch(p -> p.name.equalsIgnoreCase(name.strip()));
    }

    /** @return новый проект или null, если имя пустое или занято */
    public Project create(String name) throws IOException {
        if (name.isBlank() || nameTaken(name)) return null;
        Project p = new Project();
        p.id = UUID.randomUUID().toString();
        p.name = name.strip();
        p.created = p.edited = System.currentTimeMillis();
        p.pages.add(Templates.create(0));
        save(p);
        projects.add(p);
        return p;
    }

    public void save(Project p) throws IOException {
        Path tmp = dir.resolve(p.id + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
            out.writeInt(1);
            out.writeUTF(p.name);
            out.writeLong(p.created);
            out.writeLong(p.edited);
            out.writeInt(p.pages.size());
            for (Page page : p.pages) writePage(out, page);
        }
        Files.move(tmp, dir.resolve(p.id + ".comic"), StandardCopyOption.REPLACE_EXISTING);
    }

    public List<Project> sorted(Sort sort) {
        Comparator<Project> c = switch (sort) {
            case OLD_FIRST -> Comparator.comparingLong(p -> p.created);
            case NEW_FIRST -> Comparator.<Project>comparingLong(p -> p.created).reversed();
            case ALPHABET -> Comparator.comparing(p -> p.name, String.CASE_INSENSITIVE_ORDER);
            case LAST_EDITED -> Comparator.<Project>comparingLong(p -> p.edited).reversed();
        };
        return projects.stream().sorted(c).toList();
    }

    private static void writePage(DataOutputStream out, Page page) throws IOException {
        out.writeInt(page.panels.size());
        for (Panel p : page.panels) {
            out.writeInt(p.pts.size());
            for (double[] v : p.pts) { out.writeDouble(v[0]); out.writeDouble(v[1]); }
            out.writeInt(p.bg);
            out.writeUTF(p.image);
            out.writeDouble(p.ix); out.writeDouble(p.iy); out.writeDouble(p.scale);
        }
    }

    private static Page readPage(DataInputStream in) throws IOException {
        Page page = new Page();
        for (int n = in.readInt(); n > 0; n--) {
            Panel p = new Panel();
            for (int k = in.readInt(); k > 0; k--) p.pts.add(new double[]{in.readDouble(), in.readDouble()});
            p.bg = in.readInt();
            p.image = in.readUTF();
            p.ix = in.readDouble(); p.iy = in.readDouble(); p.scale = in.readDouble();
            page.panels.add(p);
        }
        return page;
    }

    /** Снимок страницы для отмены действий. */
    public static byte[] snapshot(Page page) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            writePage(new DataOutputStream(bytes), page);
            return bytes.toByteArray();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public static Page restore(byte[] data) {
        try { return readPage(new DataInputStream(new ByteArrayInputStream(data))); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
