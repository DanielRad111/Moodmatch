package com.moodmatch.service.external;

import com.moodmatch.enums.Emotion;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiServiceClient {

    private final WebClient aiServiceWebClient;

    /**
     * Calls the AI service /predict endpoint with an image file.
     * Returns the predicted emotion and confidence.
     */
    public Map<String, Object> recognizeEmotion(MultipartFile file) throws IOException {
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("file", new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
                return file.getOriginalFilename();
            }
        }).contentType(MediaType.parseMediaType(file.getContentType()));

        @SuppressWarnings("unchecked")
        Map<String, Object> response = aiServiceWebClient.post()
                .uri("/predict")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData(builder.build()))
                .retrieve()
                .bodyToMono(Map.class)
                .block();

        if (response == null || !response.containsKey("predictions")) {
            throw new RuntimeException("Invalid response from AI service");
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> predictions = (List<Map<String, Object>>) response.get("predictions");
        if (predictions.isEmpty()) {
            throw new RuntimeException("No faces detected in the image");
        }

        // Return the first (most prominent) face prediction
        Map<String, Object> prediction = predictions.get(0);
        return Map.of(
                "emotion", Emotion.valueOf(((String) prediction.get("emotion")).toUpperCase()),
                "confidence", ((Number) prediction.get("confidence")).doubleValue());
    }
}
