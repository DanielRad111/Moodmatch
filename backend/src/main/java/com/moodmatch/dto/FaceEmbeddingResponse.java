package com.moodmatch.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

@Data
public class FaceEmbeddingResponse {

    /** 512-dimensional ArcFace embedding returned by the AI microservice. */
    private List<Float> embedding;

    /** Number of faces detected in the submitted image. */
    @JsonProperty("face_count")
    private int faceCount;
}
