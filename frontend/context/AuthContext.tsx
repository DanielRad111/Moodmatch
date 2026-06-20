'use client';

import { createContext, useContext, useEffect, useState, useCallback } from 'react';
import { authApi, faceAuthApi } from '@/lib/api';
import type { UserResponse, LoginRequest, RegisterRequest } from '@/types/api';

interface AuthState {
  user: UserResponse | null;
  isLoading: boolean;
  isAuthenticated: boolean;
  login: (data: LoginRequest) => Promise<void>;
  loginWithFace: (imageBase64: string) => Promise<void>;
  register: (data: RegisterRequest) => Promise<void>;
  registerFace: (imageBase64: string) => Promise<void>;
  logout: () => void;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  // On mount, rehydrate user from sessionStorage if a token exists.
  useEffect(() => {
    const stored = sessionStorage.getItem('user');
    if (stored) {
      try {
        setUser(JSON.parse(stored));
      } catch {
        sessionStorage.removeItem('user');
      }
    }
    setIsLoading(false);
  }, []);

  const saveSession = (accessToken: string, refreshToken: string, userData: UserResponse) => {
    sessionStorage.setItem('accessToken', accessToken);
    sessionStorage.setItem('refreshToken', refreshToken);
    sessionStorage.setItem('user', JSON.stringify(userData));
    setUser(userData);
  };

  const login = useCallback(async (data: LoginRequest) => {
    const res = await authApi.login(data);
    saveSession(res.accessToken, res.refreshToken, res.user);
  }, []);

  const loginWithFace = useCallback(async (imageBase64: string) => {
    const res = await faceAuthApi.login(imageBase64);
    saveSession(res.accessToken, res.refreshToken, res.user);
  }, []);

  const register = useCallback(async (data: RegisterRequest) => {
    const res = await authApi.register(data);
    saveSession(res.accessToken, res.refreshToken, res.user);
  }, []);

  const registerFace = useCallback(async (imageBase64: string) => {
    await faceAuthApi.register(imageBase64);
  }, []);

  const logout = useCallback(() => {
    sessionStorage.removeItem('accessToken');
    sessionStorage.removeItem('refreshToken');
    sessionStorage.removeItem('user');
    setUser(null);
  }, []);

  return (
    <AuthContext.Provider
      value={{ user, isLoading, isAuthenticated: !!user, login, loginWithFace, register, registerFace, logout }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
