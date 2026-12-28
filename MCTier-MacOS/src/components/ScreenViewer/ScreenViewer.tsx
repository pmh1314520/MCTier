import React, { useEffect, useRef, useState } from 'react';
import { ScreenTools } from './ScreenTools';
import { getCurrentWebviewWindow } from '@tauri-apps/api/webviewWindow';
import { useTranslation } from 'react-i18next';
import { tl } from '../../i18n';
import { screenShareService } from '../../services/screenShare/ScreenShareService';
import { isSafeResourceId, sanitizeUntrustedText } from '../../security/trustBoundary';
import './ScreenViewer.css';

interface ScreenViewerProps {
  shareId: string;
  playerName: string;
}

export const ScreenViewer: React.FC<ScreenViewerProps> = ({ shareId, playerName }) => {
  useTranslation();
  const videoRef = useRef<HTMLVideoElement>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const safeShareId = isSafeResourceId(shareId) ? shareId : '';
  const safePlayerName = sanitizeUntrustedText(playerName, 64).trim() || tl('未知玩家', 'Unknown Player');

  useEffect(() => {
    if (!safeShareId) {
      setError(tl('屏幕共享标识无效', 'Invalid screen share identifier'));
      setIsLoading(false);
      return;
    }

    let checkInterval: ReturnType<typeof setInterval> | undefined;
    const handleEscape = (event: KeyboardEvent) => {
      if (event.key !== 'Escape' || document.querySelector('.screen-tools-menu')) return;
      event.preventDefault();
      screenShareService.stopViewingScreen(safeShareId);
      void getCurrentWebviewWindow().close();
    };
    window.addEventListener('keydown', handleEscape, true);
    let attempts = 0;
    const maxAttempts = 100; // 10秒超时

    const checkForStream = async () => {
      attempts++;
      
      try {
        console.log(`⏳ [ScreenViewer] 尝试从服务获取流... (${attempts}/${maxAttempts})`);
        
        // 从screenShareService获取流
        const stream = screenShareService.getRemoteStream(safeShareId);
        
        // A MediaStream can report `active=false` briefly while its first
        // remote track is negotiating. Bind it as soon as it has tracks;
        // waiting for `active` caused viewers to stay on “等待画面”.
        if (stream && stream.getTracks().length > 0) {
          console.log('✅ [ScreenViewer] 从服务获取到屏幕流');
          
          if (videoRef.current) {
            videoRef.current.srcObject = stream;
            await videoRef.current.play().catch(() => undefined);
            setIsLoading(false);
            console.log('✅ [ScreenViewer] 视频播放成功');
            
            if (checkInterval) {
              clearInterval(checkInterval);
            }
            return;
          }
        }
        
        // 如果超时
        if (attempts >= maxAttempts) {
          console.error('❌ [ScreenViewer] 等待屏幕流超时');
          setError(tl('无法获取屏幕共享流，请重试', 'Unable to get the screen share stream, please retry'));
          setIsLoading(false);
          if (checkInterval) {
            clearInterval(checkInterval);
          }
        }
      } catch (err) {
        console.error('❌ [ScreenViewer] 获取流时出错:', err);
        
        if (attempts >= maxAttempts) {
          setError(tl('获取屏幕共享流失败', 'Failed to get the screen share stream'));
          setIsLoading(false);
          if (checkInterval) {
            clearInterval(checkInterval);
          }
        }
      }
    };

    // 立即检查一次
    checkForStream();

    // 开始轮询
    checkInterval = setInterval(checkForStream, 100);

    return () => {
      if (checkInterval) {
        clearInterval(checkInterval);
      }
      window.removeEventListener('keydown', handleEscape, true);
      screenShareService.stopViewingScreen(safeShareId, false);
      if (videoRef.current) {
        videoRef.current.srcObject = null;
      }
    };
  }, [safeShareId]);

  // 添加关闭窗口的处理
  const handleClose = async () => {
    const currentWindow = getCurrentWebviewWindow();
    await currentWindow.close();
  };

  return (
    <div className="screen-viewer">
      <ScreenTools title={tl(`${safePlayerName} 的屏幕`, `${safePlayerName}'s screen`)} onStop={handleClose} />

      {/* 视频显示区域 */}
      <div className="viewer-content">
        {isLoading && (
          <div className="viewer-loading">
            <div className="loading-spinner" />
            <p>{tl('正在加载屏幕...', 'Loading screen...')}</p>
          </div>
        )}

        {error && (
          <div className="viewer-error">
            <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <circle cx="12" cy="12" r="10" />
              <path d="M12 8v5" strokeLinecap="round" />
              <circle cx="12" cy="16" r="0.8" fill="currentColor" stroke="none" />
            </svg>
            <p>{error}</p>
            <button className="retry-btn" onClick={handleClose}>
              {tl('关闭窗口', 'Close Window')}
            </button>
          </div>
        )}

        <video
          ref={videoRef}
          className="viewer-video"
          autoPlay
          playsInline
          style={{ display: isLoading || error ? 'none' : 'block' }}
        />
      </div>
    </div>
  );
};

