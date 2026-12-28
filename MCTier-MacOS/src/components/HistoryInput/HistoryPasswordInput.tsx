import React, { useState, useEffect } from 'react';
import { Input } from 'antd';
import { useTranslation } from 'react-i18next';
import { tl } from '../../i18n';
import './HistoryInput.css';
import './HistoryPasswordInput.css';

interface HistoryPasswordInputProps {
  value?: string;
  onChange?: (value: string) => void;
  historyKey: string;
  maxHistory?: number;
  placeholder?: string;
  size?: 'large' | 'middle' | 'small';
  disabled?: boolean;
}

/** Never save or offer past passwords. */
export const HistoryPasswordInput: React.FC<HistoryPasswordInputProps> = ({
  value,
  onChange,
  historyKey,
  placeholder,
  size = 'large',
  disabled = false,
}) => {
  useTranslation();
  const [showPassword, setShowPassword] = useState(false);
  useEffect(() => {
    try { localStorage.removeItem(`mctier_history_${historyKey}`); } catch { /* Storage disabled. */ }
  }, [historyKey]);

  const togglePasswordVisibility = (e: React.MouseEvent) => {
    e.preventDefault();
    e.stopPropagation();
    setShowPassword(!showPassword);
  };

  return (
    <div className="history-input-container">
      <div className="password-input-wrapper">
        <Input
          type={showPassword ? 'text' : 'password'}
          value={value}
          onChange={event => onChange?.(event.target.value)}
          placeholder={placeholder}
          size={size}
          disabled={disabled}
          autoComplete="off"
          className="password-input-field"
        />
        <button
          type="button"
          className="password-toggle-btn"
          onClick={togglePasswordVisibility}
          aria-label={showPassword ? tl('隐藏密码', 'Hide password') : tl('显示密码', 'Show password')}
          disabled={disabled}
          aria-pressed={showPassword}
        >
          {showPassword ? (
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24" />
              <line x1="1" y1="1" x2="23" y2="23" />
            </svg>
          ) : (
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z" />
              <circle cx="12" cy="12" r="3" />
            </svg>
          )}
        </button>
      </div>
    </div>
  );
};
