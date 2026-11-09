package com.Lumina.service.academy;
import com.Lumina.entity.academy.*;
import com.Lumina.repository.academy.AcademyAssetRepository;
import com.Lumina.exception.UnauthorizedException;
import io.minio.*;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import java.time.Instant;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class AcademyStorageTest {
    AcademyService academy;AcademyAssetRepository assets;MinioClient storage,browser;AcademyStorage service;
    UUID id=UUID.randomUUID();
    @BeforeEach void setup(){academy=mock(AcademyService.class);assets=mock(AcademyAssetRepository.class);storage=mock(MinioClient.class);browser=mock(MinioClient.class);service=new AcademyStorage(storage,assets,academy,browser);ReflectionTestUtils.setField(service,"bucket","qa-bucket");}
    @Test void deniedAudienceNeverGetsStorageUrl(){when(academy.requireVisible(id)).thenThrow(new UnauthorizedException("Wrong batch"));assertThrows(UnauthorizedException.class,()->service.open(id,false));verifyNoInteractions(storage,browser,assets);}
    @Test void unreleasedAnswerCannotBeOpened(){var p=new AcademyPost();p.setAnswerReleaseAt(Instant.now().plusSeconds(3600));when(academy.requireVisible(id)).thenReturn(p);assertThrows(UnauthorizedException.class,()->service.open(id,true));verifyNoInteractions(storage,browser,assets);}
    @Test void releasedDocumentUsesBrowserStorageAndBoundedExpiry() throws Exception {
        var p=new AcademyPost();p.setId(id);p.setTitle("Notes");p.setKind(AcademyPost.Kind.NOTE);p.setAssetId(UUID.randomUUID());p.setAvailableUntil(Instant.now().plusSeconds(20));when(academy.requireVisible(id)).thenReturn(p);
        var a=new AcademyAsset();a.setFilename("notes.pdf");a.setObjectKey("academy/qa/notes.pdf");when(assets.findById(p.getAssetId())).thenReturn(Optional.of(a));
        when(browser.getPresignedObjectUrl(any())).thenReturn("https://storage.example.test/temporary");assertTrue(service.open(id,false).get("url").contains("temporary"));
        var captured=org.mockito.ArgumentCaptor.forClass(GetPresignedObjectUrlArgs.class);verify(browser).getPresignedObjectUrl(captured.capture());assertTrue(captured.getValue().expiry()<=20);verifyNoInteractions(storage);
    }
}
