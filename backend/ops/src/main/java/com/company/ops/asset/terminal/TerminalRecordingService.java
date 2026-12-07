package com.company.ops.asset.terminal;

import com.company.ops.common.exception.ApiException;
import java.io.*;import java.nio.file.*;import java.security.MessageDigest;import java.time.*;import java.util.*;
import org.springframework.beans.factory.annotation.Value;import org.springframework.core.io.Resource;import org.springframework.core.io.FileSystemResource;import org.springframework.http.HttpStatus;import org.springframework.scheduling.annotation.Scheduled;import org.springframework.stereotype.Service;import tools.jackson.databind.ObjectMapper;

@Service
public class TerminalRecordingService {
    private final Path root;private final ObjectMapper json;private final long maxBytes;private final int retentionDays;
    public TerminalRecordingService(@Value("${app.web-ssh.recording-directory:./data/session-recordings}")String directory,@Value("${app.web-ssh.recording-max-bytes:52428800}")long maxBytes,@Value("${app.web-ssh.recording-retention-days:180}")int retentionDays,ObjectMapper json){this.root=Path.of(directory).toAbsolutePath().normalize();this.maxBytes=Math.max(1024*1024,maxBytes);this.retentionDays=Math.max(1,retentionDays);this.json=json;}
    public Recorder open(String sessionId,Instant startedAt) throws IOException{Files.createDirectories(root);Path file=resolve(sessionId+".ndjson");return new Recorder(file,startedAt,json,maxBytes);}
    public Resource load(String objectKey){Path file=resolve(objectKey);if(!Files.isRegularFile(file))throw new ApiException(HttpStatus.NOT_FOUND,"会话录像不存在或已过保留期");return new FileSystemResource(file);}
    private Path resolve(String key){Path file=root.resolve(key).normalize();if(!file.startsWith(root)||key.contains("/")||key.contains("\\"))throw new ApiException(HttpStatus.BAD_REQUEST,"录像对象键无效");return file;}
    @Scheduled(cron="0 40 3 * * *")public void purge(){try{if(!Files.isDirectory(root))return;Instant cutoff=Instant.now().minus(Duration.ofDays(retentionDays));try(var files=Files.list(root)){files.filter(Files::isRegularFile).forEach(file->{try{if(Files.getLastModifiedTime(file).toInstant().isBefore(cutoff))Files.deleteIfExists(file);}catch(IOException ignored){}});}}catch(IOException ignored){}}
    public static final class Recorder implements AutoCloseable{private final Path file;private final Instant started;private final ObjectMapper json;private final long maxBytes;private final BufferedWriter writer;private long written;private boolean closed;private Recorder(Path file,Instant started,ObjectMapper json,long maxBytes)throws IOException{this.file=file;this.started=started;this.json=json;this.maxBytes=maxBytes;writer=Files.newBufferedWriter(file,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);}
      public synchronized void output(byte[] data)throws IOException{if(closed||written>=maxBytes)return;String line=json.writeValueAsString(Map.of("offsetMillis",Math.max(0,Duration.between(started,Instant.now()).toMillis()),"data",Base64.getEncoder().encodeToString(data)))+System.lineSeparator();if(written+line.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>maxBytes)return;writer.write(line);writer.flush();written+=line.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;}
      public synchronized RecordingMetadata finish()throws IOException{if(!closed){closed=true;writer.close();}byte[] digest;try(InputStream in=Files.newInputStream(file)){MessageDigest md=MessageDigest.getInstance("SHA-256");in.transferTo(new OutputStream(){public void write(int b){md.update((byte)b);}public void write(byte[] b,int o,int l){md.update(b,o,l);}});digest=md.digest();}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}return new RecordingMetadata(file.getFileName().toString(),HexFormat.of().formatHex(digest),Files.size(file));}
      @Override public void close(){try{finish();}catch(IOException ignored){}}
    }
    public record RecordingMetadata(String objectKey,String sha256,long sizeBytes){}
}
