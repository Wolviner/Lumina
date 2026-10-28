package com.Lumina.service;

import com.Lumina.entity.content.Video;
import com.sun.net.httpserver.HttpServer;
import io.minio.*;
import org.junit.jupiter.api.Test;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the real MinIO SDK and signed HTTP part PUTs against a small S3 protocol fixture. */
class MultipartStorageHttpTest {
    @Test void sdkInitiatesSignsListsCompletesAndAbortsMultipartRequests() throws Exception {
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        Map<Integer,byte[]> bytes=new ConcurrentHashMap<>();
        List<String> completionBodies=Collections.synchronizedList(new ArrayList<>());
        List<String> deletes=Collections.synchronizedList(new ArrayList<>());
        server.createContext("/test/raw/input.mp4",exchange -> {
            String query=Objects.toString(exchange.getRequestURI().getRawQuery(),"");
            String body;
            switch(exchange.getRequestMethod()) {
                case "POST" -> {
                    if(query.contains("uploadId=")) {
                        completionBodies.add(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                        body="<CompleteMultipartUploadResult><Location>http://localhost/test/raw/input.mp4</Location><Bucket>test</Bucket><Key>raw/input.mp4</Key><ETag>completed</ETag></CompleteMultipartUploadResult>";
                    } else body="<InitiateMultipartUploadResult><Bucket>test</Bucket><Key>raw/input.mp4</Key><UploadId>session</UploadId></InitiateMultipartUploadResult>";
                }
                case "PUT" -> {
                    var number=Arrays.stream(query.split("&")).filter(p -> p.startsWith("partNumber=")).findFirst().orElseThrow().substring(11);
                    byte[] data=exchange.getRequestBody().readAllBytes();bytes.put(Integer.parseInt(number),data);
                    exchange.getResponseHeaders().add("ETag","\"part-"+number+"\"");body="";
                }
                case "GET" -> {
                    StringBuilder parts=new StringBuilder();
                    bytes.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> parts.append("<Part><PartNumber>").append(entry.getKey())
                        .append("</PartNumber><LastModified>2026-10-24T00:00:00.000Z</LastModified><ETag>part-").append(entry.getKey()).append("</ETag><Size>").append(entry.getValue().length).append("</Size></Part>"));
                    body="<ListPartsResult><Bucket>test</Bucket><Key>raw/input.mp4</Key><UploadId>session</UploadId>"
                        +"<Initiator><ID>test</ID><DisplayName>test</DisplayName></Initiator><Owner><ID>test</ID><DisplayName>test</DisplayName></Owner>"
                        +"<StorageClass>STANDARD</StorageClass><PartNumberMarker>0</PartNumberMarker><NextPartNumberMarker>1</NextPartNumberMarker><MaxParts>1000</MaxParts><IsTruncated>false</IsTruncated>"+parts+"</ListPartsResult>";
                }
                case "DELETE" -> { deletes.add(query);exchange.sendResponseHeaders(204,-1);exchange.close();return; }
                default -> throw new IllegalStateException("Unexpected request");
            }
            byte[] response=body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type","application/xml");
            exchange.sendResponseHeaders(200,response.length);exchange.getResponseBody().write(response);exchange.close();
        });
        server.start();
        try {
            String endpoint="http://127.0.0.1:"+server.getAddress().getPort();
            var async=MinioAsyncClient.builder().endpoint(endpoint).region("us-east-1").credentials("TESTKEY","TESTSECRET").build();
            var signer=MinioClient.builder().endpoint(endpoint).region("us-east-1").credentials("TESTKEY","TESTSECRET").build();
            var storage=new MultipartStorage(async,signer,300);
            var video=Video.builder().bucketName("test").objectKey("raw/input.mp4").contentType("video/mp4").build();
            video.setMultipartUploadId(storage.begin(video));assertEquals("session",video.getMultipartUploadId());
            String url=storage.sign(video,1);
            assertTrue(url.contains("X-Amz-Signature="));assertTrue(url.contains("partNumber=1"));
            byte[] payload="actual-file-bytes".getBytes(StandardCharsets.UTF_8);
            try(var http=HttpClient.newHttpClient()) {
                var response=http.send(HttpRequest.newBuilder(URI.create(url)).PUT(HttpRequest.BodyPublishers.ofByteArray(payload)).build(),HttpResponse.BodyHandlers.discarding());
                assertEquals(200,response.statusCode());
            }
            var parts=storage.parts(video);assertEquals(1,parts.size());assertEquals(payload.length,parts.getFirst().partSize());
            assertArrayEquals(payload,bytes.get(1));storage.complete(video,parts);
            assertTrue(completionBodies.getFirst().contains("<PartNumber>1</PartNumber>"));
            storage.abort(video);assertTrue(deletes.getFirst().contains("uploadId=session"));
        } finally { server.stop(0); }
    }
}
