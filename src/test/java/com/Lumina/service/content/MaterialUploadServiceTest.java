package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.entity.content.*;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.repository.content.LessonRepository;
import io.minio.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class MaterialUploadServiceTest {
    @Mock ContentAccessService access;
    @Mock LessonRepository lessons;
    @Mock MaterialService materials;
    @Mock MinioClient minio;
    @InjectMocks MaterialUploadService service;
    UUID courseId=UUID.randomUUID();
    @BeforeEach void setup() { ReflectionTestUtils.setField(service,"bucket","uploads"); }
    MockMultipartFile file(String name) { return new MockMultipartFile("file",name,"application/octet-stream",new byte[]{1,2,3}); }
    @Test void foreignLessonIsRejectedBeforeStorageWrite() {
        assertThrows(ResourceNotFoundException.class,()->service.upload(courseId,file("guide.pdf"),"Guide",null,UUID.randomUUID(),AccessType.ENROLLED,true));
        verifyNoInteractions(minio,materials);
    }
    @Test void executableDocumentIsNotAccepted() {
        assertThrows(IllegalArgumentException.class,()->service.upload(courseId,file("index.html"),"Guide",null,null,AccessType.FREE,true));
        verifyNoInteractions(minio,materials);
    }
    @Test void uploadedObjectIsRemovedIfDatabaseRegistrationFails() throws Exception {
        when(minio.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        when(materials.create(eq(courseId),any(MaterialRequest.class))).thenThrow(new IllegalStateException("Registration failed"));
        assertThrows(IllegalStateException.class,()->service.upload(courseId,file("guide.pdf"),"Guide",null,null,AccessType.ENROLLED,true));
        verify(minio).removeObject(any(RemoveObjectArgs.class));
    }
}
