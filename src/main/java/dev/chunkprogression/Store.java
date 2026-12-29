package dev.chunkprogression;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

final class Store {
    static final Gson JSON=new GsonBuilder().disableHtmlEscaping().create();
    static final Gson PRETTY=new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    static <T> T read(Path path,Class<T> type,T def) throws IOException {
        if(!Files.exists(path))return def;
        try(var reader=Files.newBufferedReader(path,StandardCharsets.UTF_8)){
            T value=JSON.fromJson(reader,type);
            if(value==null)throw new IOException("Empty file "+path);
            return value;
        }catch(RuntimeException e){throw new IOException("Invalid progression data: "+path,e);}
    }
    static void write(Path path,Object object) throws IOException {
        Files.createDirectories(path.getParent());
        Path tmp=path.resolveSibling(path.getFileName()+".tmp");
        try(var writer=Files.newBufferedWriter(tmp,StandardCharsets.UTF_8)){PRETTY.toJson(object,writer);}
        try{Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
        catch(AtomicMoveNotSupportedException e){Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);}
    }
}
