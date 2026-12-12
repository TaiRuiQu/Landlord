package dev.rivervalley.landlord.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static java.nio.file.StandardCopyOption.*;

/** A single authoritative season per world. Never create a new one over a damaged save. */
public final class Archive {
    public static final Gson JSON = new GsonBuilder().disableHtmlEscaping().enableComplexMapKeySerialization().create();
    private final Path folder;
    private final Path file;

    public Archive(Path folder) {
        this.folder = folder.toAbsolutePath().normalize();
        this.file = this.folder.resolve("season.json");
    }

    public Season load(long now, Pos spawn) {
        if (!Files.exists(file)) {
            if (Files.exists(folder.resolve("season.previous.json")))
                throw new IllegalStateException("缺少当前赛季存档，请先核对备份 " + folder);
            Season s = new Season(now,spawn);
            Path previous = folder.resolve("previous-standings.json");
            if (Files.exists(previous)) {
                Summary summary = read(previous,Summary.class);
                if (summary==null || summary.season()<1 || summary.standings()==null)
                    throw new IllegalStateException("上季成绩单无效 "+previous);
                s.number = summary.season()+1;
                s.previousStandings.addAll(summary.standings());
                for (Season.Standing person : summary.standings()) {
                    int choices=person.rank()==1?2:person.rank()<=3?1:0;
                    if (person.id()==null || person.rank()<1 || person.choices()!=choices ||
                            s.eligibility.putIfAbsent(person.id(),choices)!=null)
                        throw new IllegalStateException("上季排名或奖励数据无效 "+previous);
                }
                Path picks = folder.resolve("featured.json");
                if (Files.exists(picks)) {
                    Tech[] ids=read(picks,Tech[].class);
                    if (ids==null || ids.length!=3 || Arrays.asList(ids).contains(null)
                            || new HashSet<>(Arrays.asList(ids)).size()!=3)
                        throw new IllegalStateException("featured.json 应包含三个不同的科技编号");
                    s.featured.addAll(List.of(ids));
                }
            }
            return s;
        }
        Season s = read(file,Season.class);
        if (s==null || s.schema<1 || s.schema>2 || s.start<=0 || s.now<s.start || s.end<s.now || s.spawn==null ||
                s.mines==null || !s.mines.keySet().containsAll(List.of(1,2,3)) || s.schema==2 && s.mines.size()!=MineSites.COUNT ||
                s.mines.entrySet().stream().anyMatch(e->e.getValue()==null || e.getKey()==null || e.getKey()<1 ||
                        e.getKey()>MineSites.COUNT || e.getValue().id!=e.getKey() || e.getValue().post==null || e.getValue().loan==null))
            throw new IllegalStateException("无法读取 Landlord 赛季存档 " + file);
        if (s.schema==1) {
            for (Mine m:s.mines.values()) m.radius=0;
            for (var r : s.realms.values()) r.tightBorder=true;
            for (var r : s.unclaimed) r.tightBorder=true;
        }
        MineSites.populate(s);
        s.index();
        return s;
    }

    public static <T> T read(Path path, Class<T> type) {
        try (var reader=Files.newBufferedReader(path,StandardCharsets.UTF_8)) {
            return JSON.fromJson(reader,type);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public void save(Season season) {
        try {
            Files.createDirectories(folder);
            String data=JSON.toJson(season);
            if (Files.isRegularFile(file)) Files.copy(file,folder.resolve("season.previous.json"),REPLACE_EXISTING);
            write(file,data);
            if (season.closed) export(season);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public record Summary(int season, long start, long end, List<Season.Standing> standings) {}

    /** Portable, one-season handoff. Never rename, delete or replace any playable world. */
    public Path handoff(Season season,List<Tech> choices) {
        Rule.require(season.closed,"结算后才能生成下季资格包");
        Rule.require(choices.size()==3 && new HashSet<>(choices).size()==3,"请选择三项不同科技");
        Path destination=folder.resolve("season-"+(season.number+1)+"-starter.zip");
        Path temp=destination.resolveSibling(destination.getFileName()+".tmp");
        try {
            Files.createDirectories(folder);
            var summary=new Summary(season.number,season.start,season.now,season.ranking());
            try (var zip=new ZipOutputStream(Files.newOutputStream(temp))) {
                zip.putNextEntry(new ZipEntry("data/landlord/previous-standings.json"));
                zip.write(JSON.toJson(summary).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
                zip.putNextEntry(new ZipEntry("data/landlord/featured.json"));
                zip.write(JSON.toJson(choices).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            publish(temp,destination);
            return destination;
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public void export(Season s) {
        try {
            Files.createDirectories(folder);
            write(folder.resolve("standings.json"),JSON.toJson(new Summary(s.number,s.start,s.now,s.ranking())));
            Map<UUID,List<String>> histories = new LinkedHashMap<>();
            s.realms.forEach((id,r) -> histories.put(id,r.history));
            write(folder.resolve("chronicles.json"),JSON.toJson(histories));
            Map<UUID,Ledger> metrics=new LinkedHashMap<>();
            s.realms.forEach((id,r)->metrics.put(id,r.ledger));
            write(folder.resolve("playtest.json"),JSON.toJson(metrics));
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public static void write(Path dest, String text) throws IOException {
        Path temp=dest.resolveSibling(dest.getFileName()+".tmp");
        try (FileChannel ch=FileChannel.open(temp,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE)) {
            ByteBuffer data=StandardCharsets.UTF_8.encode(text);
            while (data.hasRemaining()) ch.write(data);
            ch.force(true);
        }
        publish(temp,dest);
    }

    private static void publish(Path temp,Path dest) throws IOException {
        try { Files.move(temp,dest,ATOMIC_MOVE,REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException unsupported) { Files.move(temp,dest,REPLACE_EXISTING); }
    }
}
