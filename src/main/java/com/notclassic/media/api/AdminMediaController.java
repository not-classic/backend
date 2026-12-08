package com.notclassic.media.api;

import com.notclassic.media.application.MediaService;
import com.notclassic.media.application.MediaService.Folder;
import com.notclassic.media.application.MediaService.Upload;
import com.notclassic.shared.api.ApiException;
import com.notclassic.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Tag(name = "Admin — Media")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RestController
@RequestMapping("/api/v1/admin/media")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminMediaController {

    private final MediaService media;

    public record UploadResponse(String key, String url, String contentType, long size, Integer width, Integer height) {
        static UploadResponse from(Upload u) {
            return new UploadResponse(u.key(), u.url(), u.contentType(), u.size(), u.width(), u.height());
        }
    }

    @Operation(summary = "Upload an image (JPEG, PNG, WebP, AVIF) or an MP4 video, max 10 MB")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public UploadResponse upload(@RequestPart("file") MultipartFile file,
                                 @RequestParam(defaultValue = "PRODUCTS") Folder folder) {
        try {
            return UploadResponse.from(media.upload(file.getBytes(), folder));
        } catch (IOException e) {
            throw ApiException.unprocessable("media.unreadable", "The uploaded file could not be read.");
        }
    }
}
