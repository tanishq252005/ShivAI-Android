package com.shivai.memory;

import java.io.*;
import java.nio.file.Files;
import java.util.*;

/** Three-hour recordings, protected temporary audio and backups. */
public final class LongRecordingTest {
    private static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        // Temporary audio
        File f=File.createTempFile("shivai",".pcm");byte[] pcm=new byte[256000];new Random(3).nextBytes(pcm);
        AudioVault.write(f,pcm);require(Arrays.equals(pcm,AudioVault.read(f)),"clip round trip");
        byte[] disk=Files.readAllBytes(f.toPath());require(disk.length==pcm.length+AudioVault.OVERHEAD&&!new String(disk,"ISO-8859-1").contains(new String(pcm,1000,64,"ISO-8859-1")),"audio is not readable on disk");
        disk[500]^=1;Files.write(f.toPath(),disk);boolean refused=false;try{AudioVault.read(f);}catch(IOException e){refused=true;}require(refused,"changed clip refused");f.delete();
        // Time allowed for checking grows with the recording
        require(TranscriptPolicy.refinementBudgetMs(0)==600000,"at least ten minutes");
        require(TranscriptPolicy.refinementBudgetMs(3600000)==4*3600000L,"four times the audio");
        require(TranscriptPolicy.refinementBudgetMs(3*3600000L)==6*3600000L,"six-hour ceiling");
        // Speaker labels for three hours of eight-second passages
        Random r=new Random(8);double[][] people=new double[6][512];for(double[] p:people)for(int i=0;i<512;i++)p[i]=r.nextGaussian();
        List<ConversationIdentity.Reference> known=new ArrayList<>();
        for(int p=0;p<4;p++)known.add(new ConversationIdentity.Reference("P"+p,Arrays.asList(people[p],people[p]),false,"person:"+p));
        List<ConversationIdentity.Utterance> said=new ArrayList<>();
        for(int i=0;i<1350;i++){double[] v=people[i%6].clone();for(int k=0;k<512;k++)v[k]+=r.nextGaussian()*.3;said.add(new ConversationIdentity.Utterance(i*8,"we discussed item number "+i,v,600,i));}
        long t=System.nanoTime();List<ConversationIdentity.Identity> ids=ConversationIdentity.identify(said,known,true);long ms=(System.nanoTime()-t)/1000000;
        int right=0;for(int i=0;i<1350;i++)if(i%6<4&&("P"+i%6).equals(ids.get(i).name))right++;
        require(right==900,"labels stay correct over three hours: "+right);require(ms<3000,"labels too slow: "+ms);
        // Backup
        double[] v=new double[512];v[7]=.25;v[9]=-3;
        List<BackupFile.Line> lines=new ArrayList<>();for(int i=0;i<1350;i++)lines.add(new BackupFile.Line(i*8,i,i%9==0,"बजट आठ हज़ार रुपये है number "+i,"Unknown speaker",i%2==0?"Asha":null,i%2==0?"high":null,i%2==0?"person:4":null,null,i%7==0?"other words":null));
        BackupFile.Data data=new BackupFile.Data(4,Arrays.asList(new BackupFile.Person(4,"Asha","local",Arrays.asList(v))),Arrays.asList(new BackupFile.Memory(1234567890123L,"hi-in","mixed","complete",lines)));
        char[] pass="correct horse 9".toCharArray();byte[] file=BackupFile.seal(data,pass);BackupFile.Data back=BackupFile.open(file,pass);
        BackupFile.Line a=back.memories.get(0).lines.get(14),b=lines.get(14);
        require(back.owner==4&&back.people.get(0).samples.get(0)[9]==-3&&back.memories.get(0).lines.size()==1350&&a.text.equals(b.text)&&a.review.equals(b.review)&&a.candidate.equals("Asha")&&a.edited==b.edited,"backup round trip");
        require(!new String(file,"UTF-8").contains("Asha"),"backup is not readable without the password");
        int no=0;byte[] bad=file.clone();bad[file.length/2]^=1;byte[] rounds=file.clone();rounds[11]^=1;
        Object[][] cases={{file,"wrong password"},{bad,"correct horse 9"},{rounds,"correct horse 9"},{Arrays.copyOf(file,60),"correct horse 9"},{new byte[10],"correct horse 9"}};
        for(Object[] c:cases)try{BackupFile.open((byte[])c[0],((String)c[1]).toCharArray());}catch(Exception e){no++;}
        require(no==cases.length,"wrong password or damaged backup refused");
        boolean shortOne=false;try{BackupFile.seal(data,"short".toCharArray());}catch(IllegalArgumentException e){shortOne=true;}require(shortOne,"short password refused");
        System.out.println("PASS: three-hour labels in "+ms+" ms, protected audio, encrypted backup "+file.length/1024+" KB");
    }
}
