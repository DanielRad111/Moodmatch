package com.moodmatch.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class FaceAuthRequest {

    /**
     * Base64-encoded image (JPEG / PNG). Data-URI prefix is accepted and
     * stripped server-side before forwarding to the AI microservice.
     */
    @NotBlank(message = "image_base64 must not be blank")
    private String imageBase64;
}
