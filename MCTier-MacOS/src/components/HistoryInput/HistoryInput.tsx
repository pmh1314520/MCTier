import React, { useState, useEffect, useRef } from 'react';
import { Input } from 'antd';
import type { InputProps, InputRef } from 'antd';
import { motion, AnimatePresence } from 'framer-motion';
import { useTranslation } from 'react-i18next';
import { tl } from '../../i18n';
import './HistoryInput.css';

interface HistoryInputProps extends Omit<InputProps, 'onChange'> {
  value?: string;
  onChange?: (value: string) => void;
  historyKey: string;
  maxHistory?: number;
}

/**
 * 带历史记录的输入框组件
 * 支持保存和显示输入历史
 */
export const HistoryInput: React.FC<HistoryInputProps> = (props) => (
  <HistoryField key={props.historyKey} {...props} />
);

const HistoryField: React.FC<HistoryInputProps> = ({
  value,
  onChange,
  historyKey,
  maxHistory = 10,
  ...inputProps
}) => {
  useTranslation();
  const [showHistory, setShowHistory] = useState(false);
  const [history, setHistory] = useState<string[]>(() => {
    try {
      const parsed: unknown = JSON.parse(localStorage.getItem(`mctier_history_${historyKey}`) ?? '[]');
      return Array.isArray(parsed) ? parsed.filter((item): item is string => typeof item === 'string') : [];
    } catch {
      return [];
    }
  });
  const inputRef = useRef<InputRef>(null);
  const containerRef = useRef<HTMLDivElement>(null);
  const needle = value?.trim().toLowerCase();
  const filteredHistory = needle ? history.filter(item => item.toLowerCase().includes(needle)) : history;

  // 点击外部关闭历史记录
  useEffect(() => {
    const handleClickOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setShowHistory(false);
      }
    };

    if (showHistory) {
      document.addEventListener('mousedown', handleClickOutside);
    }

    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
    };
  }, [showHistory]);

  const handleFocus = () => {
    setShowHistory(true);
  };

  const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const newValue = e.target.value;
    onChange?.(newValue);
  };

  const handleSelectHistory = (item: string) => {
    onChange?.(item);
    setShowHistory(false);
    inputRef.current?.focus();
  };

  const handleBlur = (e: React.FocusEvent<HTMLInputElement>) => {
    const currentValue = e.target.value?.trim();
    
    // 保存到历史记录
    if (currentValue && currentValue.length > 0) {
      const newHistory = [
        currentValue,
        ...history.filter(item => item !== currentValue)
      ].slice(0, maxHistory);
      
      setHistory(newHistory);
      try {
        localStorage.setItem(`mctier_history_${historyKey}`, JSON.stringify(newHistory));
      } catch { /* Keep in-memory history when storage is unavailable. */ }
    }

    // 延迟关闭，以便点击历史记录项时能够触发
    setTimeout(() => {
      setShowHistory(false);
    }, 200);
  };

  const handleClearHistory = (e: React.MouseEvent) => {
    e.stopPropagation();
    setHistory([]);
    try { localStorage.removeItem(`mctier_history_${historyKey}`); } catch { /* In-memory only. */ }
    setShowHistory(false);
  };

  return (
    <div className="history-input-container" ref={containerRef}>
      <Input
        {...inputProps}
        ref={inputRef}
        value={value}
        onChange={handleChange}
        onFocus={handleFocus}
        onBlur={handleBlur}
        autoComplete="off"
      />
      
      <AnimatePresence>
        {showHistory && filteredHistory.length > 0 && (
          <motion.div
            className="history-dropdown"
            initial={{ y: -10 }}
            animate={{ y: 0 }}
            exit={{ y: -10 }}
            transition={{ duration: 0.2 }}
          >
            {/* 真实的不透明背景层 */}
            <div className="history-dropdown-bg"></div>
            
            <div className="history-header">
              <span className="history-title">{tl('历史记录', 'History')}</span>
              <button
                className="history-clear-btn"
                onClick={handleClearHistory}
                type="button"
              >
                {tl('清空', 'Clear')}
              </button>
            </div>
            <div className="history-list">
              {filteredHistory.map((item, index) => (
                <div
                  key={index}
                  className="history-item"
                  onClick={() => handleSelectHistory(item)}
                >
                  {item}
                </div>
              ))}
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
};
