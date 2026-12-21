package com.shivai.memory;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Only user-reviewed non-personal text; no audio, voice features or automatic transcript upload. */
final class CloudReview {
    static final int MAX_TEXT=3200;
    static final class Result {
        final String provider,model,output;
        final int remaining;
        Result(String p,String m,String o,int n){provider=p;model=m;output=o;remaining=n;}
    }
    static URL endpoint(String base) throws IOException {
        try{
            URI u=new URI(base.trim());
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null||!(u.getRawPath()==null||u.getRawPath().isEmpty()||"/".equals(u.getRawPath())))throw new IOException("Enter an HTTPS backend origin (without a path).");
            return new URI("https",null,u.getHost(),u.getPort(),"/v1/review",null,null).toURL();
        }catch(URISyntaxException|IllegalArgumentException e){throw new IOException("Enter a valid HTTPS backend origin.");}
    }
    static boolean validText(String t){
        return t!=null&&!t.trim().isEmpty()&&t.length()<=MAX_TEXT&&!t.matches("(?is).*([\\w.+-]+@[\\w.-]+\\.[a-z]{2,}|(?:\\+?\\d[\\s().-]*){10,}|https?://).*");
    }
    static Result review(String base,String accessToken,String provider,String excerpt)throws Exception {
        if(!validText(excerpt)||accessToken==null||accessToken.length()<32||accessToken.length()>512||accessToken.matches("(?s).*\\s.*")||!provider.matches("gemini|gpt|claude"))throw new IOException("Check the non-personal text and access token.");
        JSONObject body=new JSONObject().put("provider",provider).put("text",excerpt.trim()).put("nonPersonalConfirmed",true);
        byte[] data=body.toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection connection=(HttpURLConnection)endpoint(base).openConnection();
        try{
            connection.setRequestMethod("POST");connection.setConnectTimeout(8000);connection.setReadTimeout(28000);connection.setInstanceFollowRedirects(false);
            connection.setDoOutput(true);connection.setRequestProperty("Content-Type","application/json");connection.setRequestProperty("Authorization","Bearer "+accessToken);
            connection.setFixedLengthStreamingMode(data.length);
            try(OutputStream out=connection.getOutputStream()){out.write(data);}
            int status=connection.getResponseCode();
            if(status!=200){
                if(status==401)throw new IOException("Invalid backend access token.");
                if(status==429)throw new IOException("Review quota exhausted or busy. Offline notes are unchanged.");
                if(status==400)throw new IOException("Backend requires non-personal, non-confidential text.");
                throw new IOException("Cloud review unavailable. Your offline notes are unchanged.");
            }
            ByteArrayOutputStream result=new ByteArrayOutputStream();
            try(InputStream in=connection.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(result.size()+n>48000)throw new IOException("Review response too large.");result.write(b,0,n);}}
            JSONObject json=new JSONObject(result.toString("UTF-8"));
            String text=json.optString("output").trim(),model=json.optString("model");
            if(!provider.equals(json.optString("provider"))||text.isEmpty()||text.length()>8000||model.isEmpty())throw new IOException("Unusable review response.");
            JSONObject remaining=json.optJSONObject("remaining");
            return new Result(provider,model,text,remaining==null?-1:remaining.optInt("dailyRemaining",-1));
        }finally{connection.disconnect();}
    }
}

