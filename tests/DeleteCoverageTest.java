package com.shivai.memory;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Deleting a conversation or a person must remove every row that points to it. */
public class DeleteCoverageTest {
    static String method(String src,String name){
        int i=src.indexOf("synchronized void "+name+"(");if(i<0)throw new AssertionError("Store."+name+" not found");
        int depth=0;for(int j=src.indexOf('{',i);j<src.length();j++){char c=src.charAt(j);if(c=='{')depth++;if(c=='}'&&--depth==0)return src.substring(i,j+1);}
        throw new AssertionError("unclosed "+name);
    }
    public static void main(String[] args)throws Exception{
        String src=new String(Files.readAllBytes(Paths.get(args.length>0&&args[0].endsWith(".java")?args[0]:"app/src/main/java/com/shivai/memory/Store.java")),"UTF-8");
        Map<String,String> parentDelete=new LinkedHashMap<>();parentDelete.put("memory_id","deleteMemory");parentDelete.put("person_id","deletePerson");
        Matcher m=Pattern.compile("CREATE TABLE (?:IF NOT EXISTS )?([a-z_0-9]+)\\(([^\"]*)\\)").matcher(src);int checked=0;
        while(m.find()){
            String table=m.group(1),cols=m.group(2);
            for(Map.Entry<String,String> e:parentDelete.entrySet()){
                if(!Pattern.compile("\\b"+e.getKey()+"\\b").matcher(cols).find())continue;
                String body=method(src,e.getValue());
                if(!body.contains("db.delete(\""+table+"\""))throw new AssertionError("Store."+e.getValue()+" leaves rows in "+table);
                checked++;
            }
        }
        for(String parent:new String[]{"deleteMemory:memories","deletePerson:people"}){String[] p=parent.split(":");if(!method(src,p[0]).contains("db.delete(\""+p[1]+"\""))throw new AssertionError(p[0]+" does not delete from "+p[1]);}
        for(String name:parentDelete.values()){String b=method(src,name);if(!b.contains("beginTransaction")||!b.contains("setTransactionSuccessful"))throw new AssertionError(name+" is not all-or-nothing");}
        if(checked<4)throw new AssertionError("Found only "+checked+" child tables; the parser is broken");
        System.out.println("PASS: deleting a conversation or person removes all "+checked+" kinds of linked rows, in one transaction");
    }
}
