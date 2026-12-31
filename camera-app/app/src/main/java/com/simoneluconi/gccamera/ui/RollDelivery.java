// SPDX-License-Identifier: GPL-3.0-or-later
package com.simoneluconi.gccamera.ui;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** One session, one ordered roll. No filenames, URIs or filesystem paths accepted from clients. */
final class RollDelivery {
    interface Source { InputStream open(int number) throws IOException; }
    private final String path = "/" + UUID.randomUUID() + "/";
    private final int count;
    private final String prefix;
    private final Source source;

    RollDelivery(String id, int count, Source source) {
        if (count < 1 || count > 36 || !id.matches("[a-zA-Z0-9_-]{1,40}"))
            throw new IllegalArgumentException();
        this.count = count;
        this.prefix = "GC_" + id;
        this.source = source;
    }

    String path() { return path; }

    private String page() {
        StringBuilder html = new StringBuilder("<!doctype html><meta charset=utf-8>" +
            "<meta name=viewport content='width=device-width,initial-scale=1'><title>GC Films</title>" +
            "<style>body{background:#191917;color:#eee9dc;font:16px system-ui;margin:8% auto;padding:16px;max-width:30em}" +
            "strong{color:#ffce76;letter-spacing:3px}label{display:inline-block;padding:14px 9px;border-bottom:1px solid #555}" +
            "input{accent-color:#eca645;width:18px;height:18px;vertical-align:middle}button{margin:20px 0;padding:16px;width:100%;" +
            "background:#ffce76;color:#181816;font:bold 17px system-ui}</style>" +
            "<strong>GC FILMS &nbsp; / &nbsp; LAB</strong><h1>" + count + " developed frames</h1>" +
            "<p>All frames selected. Uncheck any you want to leave out.</p><form action='prints.zip' method=get>");
        for (int i=1; i<=count; i++)
            html.append("<label><input type=checkbox checked name=f value=").append(i).append("> ")
                .append(String.format(Locale.US,"%02d",i)).append("</label>");
        return html.append("<button>Download selected JPEGs · ZIP</button></form>" +
            "<p>Original JPEGs may include location. Keep the camera transfer screen open.</p>" +
            "<p>On iPhone, tap the ZIP in Files, open the folder, then Select All → Share → Save Images.</p>").toString();
    }

    private static void write(OutputStream out, String text) throws IOException {
        out.write(text.getBytes(StandardCharsets.UTF_8));
    }

    private static final String HEADERS = "Connection: close\r\nCache-Control: no-store\r\n" +
        "Referrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\n" +
        "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'\r\n";

    private static void reply(OutputStream out, String status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        write(out,"HTTP/1.1 "+status+"\r\n"+HEADERS+"Content-Type: text/html; charset=utf-8\r\nContent-Length: "+bytes.length+"\r\n\r\n");
        out.write(bytes);
        out.flush();
    }

    // One bounded HTTP/1.1 request per connection. Never read or echo a request body.
    void serve(InputStream in, OutputStream out, Consumer<String> progress) throws IOException {
        StringBuilder header = new StringBuilder();
        while (header.length() < 16384) {
            int b = in.read();
            if (b < 0) return;
            header.append((char)b);
            if (b == 10 && header.indexOf("\r\n\r\n",Math.max(0,header.length()-4)) >= 0) break;
        }
        if (header.length() >= 16384) return;
        String[] request = header.substring(0,header.indexOf("\r\n")).split(" ");
        if (request.length != 3 || !request[0].equals("GET") || !request[1].startsWith(path)) {
            reply(out,"404 Not Found","Session unavailable");
            return;
        }
        String route = request[1].substring(path.length());
        if (route.isEmpty()) {
            reply(out,"200 OK",page());
            return;
        }
        SortedSet<Integer> selected = new TreeSet<>();
        if (route.startsWith("prints.zip?")) {
            for (String field: route.substring("prints.zip?".length()).split("&",-1)) {
                if (!field.matches("f=[1-9][0-9]?")) { selected.clear(); break; }
                int number = Integer.parseInt(field.substring(2));
                if (number > count || !selected.add(number)) { selected.clear(); break; }
            }
        }
        if (selected.isEmpty()) {
            reply(out,"400 Bad Request","Go back and select at least one valid frame.");
            return;
        }
        // Only terminate the chunked message after a complete ZIP. A read error must
        // surface as an interrupted download, even if ZipOutputStream writes a footer.
        try {
            write(out,"HTTP/1.1 200 OK\r\n"+HEADERS+"Content-Type: application/zip\r\n"+
                "Content-Disposition: attachment; filename=\""+prefix+"_prints.zip\"\r\nTransfer-Encoding: chunked\r\n\r\n");
            OutputStream chunks = new OutputStream() {
                public void write(int b) throws IOException { write(new byte[]{(byte)b},0,1); }
                public void write(byte[] b,int offset,int length) throws IOException {
                    if (length == 0) return;
                    RollDelivery.write(out,Integer.toHexString(length)+"\r\n");
                    out.write(b,offset,length);
                    RollDelivery.write(out,"\r\n");
                }
            };
            try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(chunks,65536))) {
                zip.setLevel(0);
                byte[] buffer = new byte[65536];
                int sent=0;
                for (int i:selected) {
                    progress.accept("Sending " + (++sent) + " / " + selected.size());
                    try (InputStream photo = source.open(i)) {
                        zip.putNextEntry(new ZipEntry(String.format(Locale.US,"%s_%02d.jpg",prefix,i)));
                        int n;
                        while ((n=photo.read(buffer)) != -1) zip.write(buffer,0,n);
                        zip.closeEntry();
                    }
                }
            }
            write(out,"0\r\n\r\n");
            out.flush();
            progress.accept("Sent " + selected.size() + " · Check Files on phone");
        } catch (IOException | RuntimeException failure) {
            progress.accept("Interrupted · Check card and retry");
            throw failure;
        }
    }
}
