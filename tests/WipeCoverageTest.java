package com.shivai.memory;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Every table the database creates must be emptied by "Delete all local data". */
public class WipeCoverageTest {
    public static void main(String[] args) throws Exception {
        String src=new String(Files.readAllBytes(Paths.get(args.length>0&&args[0].endsWith(".java")?args[0]:"app/src/main/java/com/shivai/memory/Store.java")),"UTF-8");
        Set<String> created=new TreeSet<>();
        Matcher m=Pattern.compile("CREATE TABLE (?:IF NOT EXISTS )?([a-z_0-9]+)").matcher(src);
        while(m.find())created.add(m.group(1));
        created.remove("people_v6"); // temporary table inside the version-6 migration, renamed to people
        // Store needs Android, so read its list of wiped tables from the source too.
        Matcher list=Pattern.compile("PERSONAL_TABLES=\\{([^}]*)\\}").matcher(src);
        if(!list.find())throw new AssertionError("Store.PERSONAL_TABLES not found");
        Set<String> wiped=new TreeSet<>();Matcher q=Pattern.compile("\"([a-z_0-9]+)\"").matcher(list.group(1));while(q.find())wiped.add(q.group(1));
        if(!src.contains("for(String t:PERSONAL_TABLES)db.delete(t,null,null)"))throw new AssertionError("wipeAll no longer deletes PERSONAL_TABLES");
        Set<String> missing=new TreeSet<>(created);missing.removeAll(wiped);
        Set<String> unknown=new TreeSet<>(wiped);unknown.removeAll(created);
        if(created.size()<8)throw new AssertionError("Found too few tables, the parser is broken: "+created);
        if(!missing.isEmpty())throw new AssertionError("Not deleted by Delete all local data: "+missing);
        if(!unknown.isEmpty())throw new AssertionError("Wipe names tables that do not exist: "+unknown);
        System.out.println("PASS: Delete all local data empties every table ("+created.size()+": "+created+")");
    }
}
