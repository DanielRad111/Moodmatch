// Typed fetch wrappers for every backend endpoint.
// All authenticated requests automatically inject the Bearer token from localStorage.

import type {
  AuthResponse,
  LoginRequest,
  RegisterRequest,
  EmotionResponse,
  RecommendationResponse,
  RecommendationFeedback,
  RecommendationType,
  UserResponse,
  UserPreference,
  UserPreferenceRequest,
  MoodStrategy,
  Page,
  ArtistSearchResponse,
} from '@/types/api';

const BASE_URL = process.env.NEXT_PUBLIC_BACKEND_URL || 'http://localhost:8081';

// --- Core fetch helper ---

class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  authenticated = true,
): Promise<T> {
  const headers: Record<string, string> = {
    ...(options.body && !(options.body instanceof FormData)
      ? { 'Content-Type': 'application/json' }
      : {}),
    ...(options.headers as Record<string, string>),
  };

  if (authenticated) {
    const token = sessionStorage.getItem('accessToken');
    if (token) headers['Authorization'] = `Bearer ${token}`;
  }

  const res = await fetch(`${BASE_URL}${path}`, { ...options, headers });

  if (!res.ok) {
    // If the token is invalid, expired, or the user is deleted from the DB (e.g. after docker compose down -v),
    // we get a 401 or 403. We should clear the stale session and redirect to login.
    if (res.status === 401 || res.status === 403) {
      if (typeof window !== 'undefined' && window.location.pathname !== '/login') {
        sessionStorage.removeItem('accessToken');
        sessionStorage.removeItem('refreshToken');
        sessionStorage.removeItem('user');
        window.location.href = '/login';
      }
    }

    let message = `Request failed with status ${res.status}`;
    try {
      const body = await res.json();
      message = body.message || body.error || message;
    } catch {
      // ignore parse errors
    }
    throw new ApiError(res.status, message);
  }

  // Handle 204 No Content
  if (res.status === 204) return undefined as T;

  return res.json() as Promise<T>;
}

// --- Auth ---

export const authApi = {
  login: (body: LoginRequest) =>
    request<AuthResponse>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify(body),
    }, false),

  register: (body: RegisterRequest) =>
    request<AuthResponse>('/api/auth/register', {
      method: 'POST',
      body: JSON.stringify(body),
    }, false),

  refresh: (refreshToken: string) =>
    request<AuthResponse>('/api/auth/refresh', {
      method: 'POST',
      body: JSON.stringify({ refreshToken }),
    }, false),
};

export const faceAuthApi = {
  register: (imageBase64: string) =>
    request<AuthResponse>('/api/auth/face/register', {
      method: 'POST',
      body: JSON.stringify({ imageBase64 }),
    }), // Authenticated (uses Bearer token automatically)

  login: (imageBase64: string) =>
    request<AuthResponse>('/api/auth/face/login', {
      method: 'POST',
      body: JSON.stringify({ imageBase64 }),
    }, false), // Unauthenticated
};

// --- Emotions ---

export const emotionApi = {
  recognize: (file: Blob) => {
    const form = new FormData();
    form.append('file', file, 'frame.jpg');
    return request<EmotionResponse>('/api/emotions/recognize', {
      method: 'POST',
      body: form,
    });
  },

  recordManual: (emotion: string) =>
    request<EmotionResponse>('/api/emotions/manual', {
      method: 'POST',
      body: JSON.stringify({ emotion }),
    }),

  getHistory: (page = 0, size = 20) =>
    request<Page<EmotionResponse>>(`/api/emotions/history?page=${page}&size=${size}`),
};

// --- Recommendations ---

export const recommendationApi = {
  generate: (emotionRecordId: number) =>
    request<RecommendationResponse[]>(
      `/api/recommendations/generate/${emotionRecordId}`,
      { method: 'POST' },
    ),

  submitFeedback: (id: number, feedback: RecommendationFeedback) =>
    request<RecommendationResponse>(
      `/api/recommendations/${id}/feedback`,
      { method: 'PUT', body: JSON.stringify({ feedback }) },
    ),

  getHistory: (type?: RecommendationType, page = 0, size = 20) => {
    const params = new URLSearchParams({ page: String(page), size: String(size) });
    if (type) params.append('type', type);
    return request<Page<RecommendationResponse>>(`/api/recommendations/history?${params}`);
  },
};

// --- Users ---

export const userApi = {
  getMe: () => request<UserResponse>('/api/users/me'),

  updateMe: (body: Partial<UserResponse>) =>
    request<UserResponse>('/api/users/me', {
      method: 'PUT',
      body: JSON.stringify(body),
    }),

  getPreferences: () => request<UserPreference>('/api/users/me/preferences'),

  updatePreferences: (body: UserPreferenceRequest) =>
    request<UserPreference>('/api/users/me/preferences', {
      method: 'PUT',
      body: JSON.stringify(body),
    }),
};

// --- Search ---

export const searchApi = {
  searchArtists: (query: string) =>
    request<ArtistSearchResponse[]>(`/api/search/artists?q=${encodeURIComponent(query)}`),
};

export { ApiError };
