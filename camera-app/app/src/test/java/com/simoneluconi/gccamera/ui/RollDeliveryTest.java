package com.simoneluconi.gccamera.ui;

import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipInputStream;

public class RollDeliveryTest {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    private static byte[] photo(int i) {
        byte[] bytes = new byte[130000+i];
        new Random(i).nextBytes(bytes);
        return bytes;
    }
    private static byte[] request(RollDelivery delivery, String path) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        delivery.serve(new ByteArrayInputStream(("GET "+path+" HTTP/1.1\r\nHost: test\r\n\r\n")
            .getBytes(StandardCharsets.US_ASCII)),out,s -> {});
        return out.toByteArray();
    }
    private static String line(InputStream in) throws IOException {
        StringBuilder b = new StringBuilder();
        for (;;) {
            int c=in.read();
            if (c<0) throw new EOFException();
            if (c=='\r') { check(in.read()=='\n'); return b.toString(); }
            b.append((char)c);
        }
    }
    private static void verify(int count,List<Integer> selected) throws IOException {
        RollDelivery delivery = new RollDelivery("deadbeef",count,i -> new ByteArrayInputStream(photo(i)));
        StringJoiner fields = new StringJoiner("&");
        for (int i:selected) fields.add("f="+i);
        InputStream in = new ByteArrayInputStream(request(delivery,delivery.path()+"prints.zip?"+fields));
        check(line(in).contains("200 OK"));
        while (!line(in).isEmpty()) { /* headers */ }
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (;;) {
            int n = Integer.parseInt(line(in),16);
            body.write(in.readNBytes(n));
            check(line(in).isEmpty());
            if (n==0) break;
        }
        check(in.read()==-1);
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(body.toByteArray()))) {
            for (int i:selected) {
                check(zip.getNextEntry().getName().equals(String.format(Locale.US,"GC_deadbeef_%02d.jpg",i)));
                check(Arrays.equals(photo(i),zip.readAllBytes()));
            }
            check(zip.getNextEntry()==null);
        }
    }
    @Test public void preservesPhotos() throws IOException {
        for (int count:new int[]{1,12,24,36}) {
            List<Integer> all = new ArrayList<>();
            for (int i=1;i<=count;i++) all.add(i);
            verify(count,all);
        }
        verify(12,Arrays.asList(1,7,12));
    }
    @Test public void rejectsInvalidSelections() throws IOException {
        RollDelivery d = new RollDelivery("test",12,i -> { throw new AssertionError(); });
        check(new String(request(d,"/"),StandardCharsets.UTF_8).contains("404 Not Found"));
        check(new String(request(d,d.path()),StandardCharsets.UTF_8).contains("12 developed frames"));
        for (String query:new String[]{"","f=1&f=1","f=0","f=13","f=1&path=bad","f=../"}) {
            check(new String(request(d,d.path()+"prints.zip?"+query),StandardCharsets.UTF_8).contains("400 Bad Request"));
        }
    }
    @Test public void failedReadDoesNotFinishDownload() throws IOException {
        RollDelivery d = new RollDelivery("test",2,i -> {
            if (i==2) throw new IOException("card removed");
            return new ByteArrayInputStream(photo(i));
        });
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            d.serve(new ByteArrayInputStream(("GET "+d.path()+"prints.zip?f=1&f=2 HTTP/1.1\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII)),out,s -> {});
            throw new AssertionError();
        } catch (IOException expected) {
            check(!out.toString("ISO-8859-1").endsWith("\r\n0\r\n\r\n"));
        }
    }
}
