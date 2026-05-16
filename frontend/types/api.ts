// TypeScript types mirroring the backend DTOs exactly.

export type Emotion = 'ANGRY' | 'DISGUST' | 'FEAR' | 'HAPPY' | 'SAD' | 'SURPRISE' | 'NEUTRAL';
export type MoodStrategy = 'MATCHING' | 'REGULATION';
export type RecommendationType = 'MUSIC' | 'MOVIE';

export const ALL_EMOTIONS: Emotion[] = ['ANGRY', 'DISGUST', 'FEAR', 'HAPPY', 'SAD', 'SURPRISE', 'NEUTRAL'];

// --- Auth ---

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RegisterRequest {
  username: string;
  email: string;
  password: string;
  firstName?: string;
  lastName?: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserResponse;
}

// --- User ---

export interface UserResponse {
  id: number;
  email: string;
  username: string;
  firstName: string | null;
  lastName: string | null;
  avatarUrl: string | null;
  createdAt: string;
}

// --- Preferences ---

export interface UserPreference {
  id: number;
  preferredMusicGenres: string[];
  preferredArtists: string[];
  preferredMovieGenres: string[];
  moodStrategy: MoodStrategy;
  createdAt: string;
  updatedAt: string;
}

export interface UserPreferenceRequest {
  preferredMusicGenres: string[];
  preferredArtists: string[];
  preferredMovieGenres: string[];
  moodStrategy: MoodStrategy;
}

// --- Emotions ---

export interface EmotionResponse {
  id: number;
  emotion: Emotion;
  confidence: number;
  timestamp: string;
}

// --- Recommendations ---

export type RecommendationFeedback = 'LIKED' | 'DISLIKED';

export interface RecommendationResponse {
  id: number;
  type: RecommendationType;
  externalId: string;
  title: string;
  artist: string | null;
  director: string | null;
  thumbnailUrl: string | null;
  score: number;
  feedback: RecommendationFeedback | null;
  emotion: EmotionResponse;
}

// --- Pagination (Spring Page<T>) ---

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number; // current page (0-indexed)
  size: number;
}

// --- API Error ---

export interface ApiError {
  status: number;
  message: string;
}

// --- Search ---

export interface ArtistSearchResponse {
  id: string;
  name: string;
  imageUrl: string | null;
}
