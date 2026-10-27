import { invoke, isTauri } from '@tauri-apps/api/core';
import workletUrl from './nativeMicrophoneWorklet.js?url&no-inline';
import denoiseWorkletUrl from './denoiseWorklet.js?url&no-inline';
import denoiseWorkletSource from './denoiseWorklet.js?raw';
import { pcmRms } from './microphoneLevel';
import { isMacOSPlatform } from '../../utils/platform';
import { macHeadphoneMode, macMicGain, subscribeMacMicGain } from './macEchoMode';
import {
  DENOISE_HIGHPASS_HZ,
  DENOISE_PROCESSOR_NAME,
  denoiseStrength,
  noiseSuppressionActive,
  reportDenoiseRuntime,
  subscribeDenoiseSettings,
} from './noiseSuppression';

const nativeLevels = new WeakMap<MediaStream, number>();
/** Undefined for browser streams; native values come directly from WASAPI PCM. */
export function nativeMicrophoneLevel(stream: MediaStream): number | undefined {
  return nativeLevels.get(stream);
}

export type MicrophoneDevice = Pick<MediaDeviceInfo, 'deviceId' | 'kind' | 'label'> & {
  isDefault?: boolean;
  isCommunications?: boolean;
};
let supported: Promise<boolean> | undefined;
export async function resumeAudioContext(context: AudioContext): Promise<void> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  try {
    await Promise.race([
      context.resume(),
      new Promise<never>((_, reject) => {
        timer = setTimeout(
          () => reject(new Error('音频引擎未能启动，请重新开启麦克风或试音')),
          3000
        );
      }),
    ]);
    if (context.state !== 'running') throw new Error(`音频引擎状态异常: ${context.state}`);
  } finally {
    clearTimeout(timer);
  }
}
function diagnostic(stage: string, detail: string): void {
  void invoke('report_audio_diagnostic', { stage, detail }).catch(() => {});
}
export function nativeMicrophoneSupported(): Promise<boolean> {
  if (!isTauri()) return Promise.resolve(false);
  return (supported ??= invoke<boolean>('native_microphone_supported').catch((error) => {
    supported = undefined;
    throw error;
  }));
}
export async function microphoneDevices(): Promise<MicrophoneDevice[]> {
  // macOS 走 getUserMedia 采集，设备也用浏览器枚举，保证选择器里的 id 能被 getUserMedia 认。
  if (!isMacOSPlatform && (await nativeMicrophoneSupported())) {
    return invoke<MicrophoneDevice[]>('native_microphone_devices');
  }
  return (await navigator.mediaDevices.enumerateDevices()).filter(
    (device) => device.kind === 'audioinput'
  );
}

/**
 * 把降噪 worklet 装进 AudioContext。
 *
 * 优先用 blob URL（源码以 `?raw` 内联进 bundle）：打包后的应用前端资源走自定义协议，
 * 部分 WebKit 版本对 `addModule(自定义协议 URL)` 支持不完整——可能 resolve 了却从不
 * 执行处理器。blob: 属于同源脚本，行为稳定；blob 失败再退回资源 URL 兜底。
 */
async function addDenoiseModule(ctx: AudioContext): Promise<void> {
  const url = URL.createObjectURL(
    new Blob([denoiseWorkletSource], { type: 'application/javascript' })
  );
  try {
    await ctx.audioWorklet.addModule(url);
    return;
  } catch (error) {
    diagnostic('denoise-module', `blob addModule 失败: ${String(error)}`);
  } finally {
    URL.revokeObjectURL(url);
  }
  await ctx.audioWorklet.addModule(denoiseWorkletUrl);
}

/**
 * 等待 worklet 回报「处理器已启动」。
 *
 * `addModule` 成功只代表模块被解析了，处理器完全可能因为协议/上下文问题从不执行。
 * 超时即视为失败，调用方回退纯增益链路——否则降噪会静默失效而界面上毫无提示。
 */
function waitForDenoiseReady(node: AudioWorkletNode, timeoutMs = 800): Promise<boolean> {
  return new Promise((resolve) => {
    let settled = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const finish = (ready: boolean) => {
      if (settled) return;
      settled = true;
      if (timer) clearTimeout(timer);
      resolve(ready);
    };
    timer = setTimeout(() => finish(false), timeoutMs);
    node.port.onmessage = (event: MessageEvent) => {
      if (event?.data && typeof event.data === 'object' && event.data.type === 'ready') {
        finish(true);
      }
    };
    // 处理器可能在 onmessage 赋值前就发过消息；显式 start 让端口把积压的消息投递出来。
    try {
      node.port.start?.();
    } catch {
      /* ignore */
    }
  });
}

/**
 * macOS「耳机低延迟模式」的软件增益级。
 *
 * 关掉平台音频处理会同时失去 macOS 只在 VPIO 单元里提供的 AGC，原始麦克风信号因此明显
 * 偏小（用户实测：电平条有跳动，但对方听不清）。这里用一个完全由我们掌控的增益级补回：
 * 固定增益 → 压缩器限幅，等效一个简易 AGC——小信号被抬起，峰值被压住，不会削顶失真。
 *
 * 返回的轨道保留原始流的 deviceId（供调用方比对设备），并接管 stop()，让上层照常
 * 停止麦克风时会一并释放底层采集与音频图。
 */
async function applyMacMicrophoneGain(raw: MediaStream, gain: number): Promise<MediaStream> {
  // 用裸全局 AudioContext（与本文件原生采集路径一致）。不要写成 window.AudioContext：
  // 那在部分宿主环境下取不到构造函数，会让整条增益级抛异常并静默退回无增益的原始流。
  const ctx = new AudioContext();
  let handedOff = false;
  let denoiseNode: AudioWorkletNode | undefined;
  let unsubscribeDenoise: (() => void) | undefined;
  try {
    const source = ctx.createMediaStreamSource(raw);
    // 高通放在最前面：先切掉 85 Hz 以下的风噪、桌面震动与直流漂移，人声基频不受影响。
    // 用原生 BiquadFilterNode，零成本，不需要自己写滤波。
    const highpass = ctx.createBiquadFilter();
    highpass.type = 'highpass';
    highpass.frequency.value = DENOISE_HIGHPASS_HZ;
    highpass.Q.value = 0.707;
    const boost = ctx.createGain();
    boost.gain.value = gain;
    const limiter = ctx.createDynamicsCompressor();
    // 阈下线性放大、阈上压缩：人声自然，峰值受控（避免增益后削顶）。
    limiter.threshold.value = -18;
    limiter.knee.value = 12;
    limiter.ratio.value = 4;
    limiter.attack.value = 0.003;
    limiter.release.value = 0.25;
    const dest = ctx.createMediaStreamDestination();
    dest.channelCount = 1;

    // 实验性底噪抑制：只在耳机低延迟模式下插入（那是唯一关掉平台处理、需要我们补降噪
    // 的链路）。放在增益**之前**——先放大再降噪等于把噪声一起放大，limiter 还会压出泵感。
    denoiseNode = undefined;
    unsubscribeDenoise = undefined;
    if (noiseSuppressionActive()) {
      try {
        await addDenoiseModule(ctx);
        denoiseNode = new AudioWorkletNode(ctx, DENOISE_PROCESSOR_NAME, {
          numberOfInputs: 1,
          numberOfOutputs: 1,
          outputChannelCount: [1],
          channelCount: 1,
          channelCountMode: 'explicit',
          processorOptions: { strength: denoiseStrength() },
        });
      } catch (error) {
        // 降噪不可用时退回纯增益链路：有底噪也好过没有声音。
        console.warn('macOS 底噪抑制不可用，使用纯增益链路:', error);
        diagnostic('denoise-error', `worklet 加载失败: ${String(error)}`);
        reportDenoiseRuntime('failed', '降噪模块加载失败');
        denoiseNode = undefined;
      }
    }

    // 图在「插入降噪」与「不插降噪」两种形态间切换：握手失败时要能就地改回来。
    const wireGraph = (withDenoise: boolean) => {
      try {
        highpass.disconnect();
      } catch {
        /* ignore */
      }
      try {
        denoiseNode?.disconnect();
      } catch {
        /* ignore */
      }
      if (withDenoise && denoiseNode) {
        highpass.connect(denoiseNode);
        denoiseNode.connect(boost);
      } else {
        highpass.connect(boost);
      }
    };

    source.connect(highpass);
    wireGraph(Boolean(denoiseNode));
    boost.connect(limiter);
    limiter.connect(dest);
    // 必须等待 AudioContext 真正处于 running 状态，避免 MediaStreamDestination 在挂起时输出静音。
    await resumeAudioContext(ctx);

    // 握手：addModule 成功 ≠ 处理器在跑。打包后的应用前端资源走自定义协议，
    // 「模块装上了但 processor 从不执行」是真实存在的失败模式——不校验的话降噪
    // 会静默失效，用户只会觉得「开了没用」。
    if (denoiseNode) {
      const ready = await waitForDenoiseReady(denoiseNode);
      if (ready) {
        reportDenoiseRuntime('active');
        diagnostic('denoise', `已生效, strength=${denoiseStrength()}`);
        // 拖动强度滑杆时只改 worklet 参数，不重建麦克风流（否则会有一声断流）。
        unsubscribeDenoise = subscribeDenoiseSettings(({ strength }) => {
          denoiseNode?.port.postMessage({ type: 'strength', value: strength });
        });
      } else {
        diagnostic('denoise-error', 'worklet 处理器未启动，回退纯增益链路');
        reportDenoiseRuntime('failed', '降噪处理器未启动');
        const failedNode = denoiseNode;
        denoiseNode = undefined;
        try {
          failedNode.port.close();
          failedNode.disconnect();
        } catch {
          /* ignore */
        }
        wireGraph(false);
      }
    }

    // 实时订阅增益变化：用户拖动滑杆时直接调整 GainNode，无需重建麦克风流，试音电平条也能实时响应。
    const unsubscribeGain = subscribeMacMicGain((nextGain) => {
      boost.gain.value = nextGain;
    });

    const outTrack = dest.stream.getAudioTracks()[0];
    const rawTrack = raw.getAudioTracks()[0];
    // 先读原始 deviceId、并捕获原始轨道的 stop 函数，之后才改写。
    // 若输出轨道与原始轨道恰是同一对象（测试宿主可能如此），改写后再遍历调用会递归到自身。
    const rawStops = raw.getTracks().map((track) => track.stop.bind(track));
    const rawDeviceId = rawTrack?.getSettings().deviceId ?? '';
    const settings = outTrack.getSettings.bind(outTrack);
    outTrack.getSettings = () => ({ ...settings(), deviceId: rawDeviceId });
    let processedStopped = false;
    outTrack.stop = () => {
      if (processedStopped) return;
      processedStopped = true;
      unsubscribeGain();
      unsubscribeDenoise?.();
      denoiseNode?.port.close();
      if (denoiseNode) reportDenoiseRuntime('idle');
      try {
        denoiseNode?.disconnect();
      } catch {
        /* ignore */
      }
      rawStops.forEach((stop) => {
        try {
          stop();
        } catch {
          /* ignore */
        }
      });
      try {
        source.disconnect();
      } catch {
        /* ignore */
      }
      try {
        void ctx.close();
      } catch {
        /* ignore */
      }
    };
    // 设备被拔掉/系统关闭麦克风时，原始轨道结束也要让处理后的轨道一起结束。
    rawTrack?.addEventListener(
      'ended',
      () => {
        outTrack.stop();
        if (rawTrack !== outTrack) outTrack.dispatchEvent(new Event('ended'));
      },
      { once: true }
    );
    handedOff = true;
    return dest.stream;
  } catch (error) {
    // `openBrowserMicrophone` 会在这里返回原始流作为安全回退；若处理图已经创建但
    // 尚未把停止责任交给输出轨道，必须主动拆图并关掉上下文。原始轨道不能在这里
    // 停止：调用方需要把它作为安全回退返回，否则一次 AudioContext 失败就会变成静音流。
    if (!handedOff) {
      unsubscribeDenoise?.();
      denoiseNode?.port.close();
      try {
        denoiseNode?.disconnect();
      } catch {
        /* ignore */
      }
      try {
        await ctx.close();
      } catch {
        /* ignore */
      }
    }
    throw error;
  }
}

/** 浏览器采集。平台没有原生实现时用它；macOS 上原生单元打不开时也用它兜底。 */
async function openBrowserMicrophone(
  deviceId: string,
  systemProcessing: boolean
): Promise<MediaStream> {
  const audio: MediaTrackConstraints = deviceId ? { deviceId: { ideal: deviceId } } : {};
  const headphoneMode = isMacOSPlatform && macHeadphoneMode();
  if (headphoneMode) {
    // macOS「耳机低延迟模式」：三项平台处理全部关闭。只要有一项为 true，WebKit 就可能启用
    // Apple 的 VPIO 全双工单元——它把采集与播放耦合进同一处理周期，双向同时收发时成为
    // 瓶颈、导致卡顿（单向正常）。戴耳机没有外放→麦克风的回声通路，AEC 本就不需要。
    // 代价是同时失去平台的 AGC/降噪，因此下面用软件增益级补回音量（见 applyMacMicrophoneGain）。
    audio.echoCancellation = false;
    audio.autoGainControl = false;
    audio.noiseSuppression = false;
  } else {
    // 默认（含外放扬声器）：开 AEC 消除「扬声器→麦克风」回声，AGC/降噪由平台提供。
    audio.echoCancellation = true;
    audio.noiseSuppression = systemProcessing;
    audio.autoGainControl = true;
  }
  const raw = await navigator.mediaDevices.getUserMedia({ audio, video: false });
  if (!headphoneMode) return raw;
  try {
    return await applyMacMicrophoneGain(raw, macMicGain());
  } catch (error) {
    // 处理图失败时回退原始流。这里不能对 raw 做 stop，因为调用方需要把它返回；
    // 失败的 AudioContext 已在 applyMacMicrophoneGain 内部关闭。
    console.warn('macOS 软件麦克风增益图失败，使用原始采集:', error);
    return raw;
  }
}

export async function openMicrophone(
  deviceId = '',
  systemProcessing = true,
  loopback = false,
  recording = false
): Promise<MediaStream> {
  // macOS：麦克风采集直接走 WKWebView 的 getUserMedia，不碰原生 CoreAudio 单元。
  // 未签名/ad-hoc 打包版里，原生 AUHAL 输入单元即使授权状态为 Authorized，coreaudiod
  // 也不认这个 TCC 授权、输入回调永不触发（日志实测 total_frames=0），采集必然静音；
  // 而且每次还白等 3 秒超时。WKWebView 的 getUserMedia 走 Apple 自己的媒体栈，TCC
  // 由系统正确处理，是打包版唯一可靠的麦克风路径。原生单元本来就是为 Windows 绕开
  // WebView2 而存在，macOS 没有这个必要。
  // 系统声音(loopback)例外：那条走 ScreenCaptureKit，没有浏览器等价实现，仍用原生。
  if (isMacOSPlatform && !loopback) {
    return openBrowserMicrophone(
      deviceId.startsWith('coreaudio:') ? '' : deviceId,
      systemProcessing
    );
  }
  if (!(await nativeMicrophoneSupported())) {
    if (loopback) {
      throw new Error(
        isMacOSPlatform
          ? 'macOS 录制系统声音需要虚拟音频设备（如 BlackHole）'
          : 'System audio recording requires Windows'
      );
    }
    return openBrowserMicrophone(deviceId, systemProcessing);
  }
  try {
    return await openNativeMicrophone(deviceId, systemProcessing, loopback, recording);
  } catch (error) {
    // Windows 绝不回退到浏览器采集：绕开 WebView2 的麦克风链路正是原生采集存在的理由。
    if (!isMacOSPlatform || loopback) throw error;
    if (error instanceof DOMException && error.name === 'NotAllowedError') throw error;
    diagnostic('capture-error', `native capture failed, falling back to browser: ${String(error)}`);
    console.warn('原生麦克风不可用，回退到浏览器采集:', error);
    return openBrowserMicrophone('', systemProcessing);
  }
}

async function openNativeMicrophone(
  deviceId: string,
  systemProcessing: boolean,
  loopback: boolean,
  recording: boolean
): Promise<MediaStream> {
  const info = await invoke<{ id: string; deviceId: string; sampleRate: number }>(
    loopback ? 'recording_system_audio_start' : 'native_microphone_start',
    { deviceId, systemProcessing, recording }
  ).catch((error) => {
    diagnostic('capture-error', String(error));
    if (String(error).startsWith('MIC_NOT_FOUND:'))
      throw new DOMException(String(error).slice(14), 'NotFoundError');
    if (String(error).startsWith('MIC_PERMISSION_DENIED:'))
      throw new DOMException(String(error).slice(22), 'NotAllowedError');
    throw new Error(String(error));
  });
  let context: AudioContext | undefined;
  let node: AudioWorkletNode | undefined;
  let track: MediaStreamTrack | undefined;
  let stopTrack: (() => void) | undefined;
  let nativeStream: MediaStream | undefined;
  let stopped = false;
  let inFlight = 0;
  let wake: (() => void) | undefined;
  const stop = (notify = false) => {
    if (stopped) return;
    stopped = true;
    if (nativeStream) nativeLevels.set(nativeStream, 0);
    wake?.();
    window.removeEventListener('beforeunload', unload);
    stopTrack?.();
    node?.disconnect();
    node?.port.close();
    void context?.close().catch(() => {});
    void invoke('native_microphone_stop', { id: info.id }).catch(() => {});
    if (notify) track?.dispatchEvent(new Event('ended'));
  };
  const unload = () => stop();
  try {
    window.addEventListener('beforeunload', unload, { once: true });
    if (info.sampleRate !== 48000) throw new Error('Unsupported microphone sample rate');
    context = new AudioContext({
      sampleRate: info.sampleRate,
      latencyHint: recording ? 'playback' : 'interactive',
    });
    if (context.sampleRate !== info.sampleRate)
      throw new Error('Audio output sample rate mismatch');
    await context.audioWorklet.addModule(workletUrl);
    if (stopped) throw new Error('Microphone initialization cancelled');
    node = new AudioWorkletNode(context, 'mctier-native-microphone', {
      numberOfInputs: 0,
      numberOfOutputs: 1,
      outputChannelCount: [1],
      processorOptions: { recording },
    });
    node.port.onmessage = (event) => {
      if (event?.data && typeof event.data === 'object') {
        diagnostic(
          'realtime',
          `source=${loopback ? 'system' : 'microphone'}, recording=${recording}, underrun=${event.data.underrun}, buffered=${event.data.buffered}`
        );
        return;
      }
      inFlight = Math.max(0, inFlight - 1);
      wake?.();
      wake = undefined;
    };
    const destination = context.createMediaStreamDestination();
    nativeStream = destination.stream;
    nativeLevels.set(nativeStream, 0);
    destination.channelCount = 1;
    node.connect(destination);
    track = destination.stream.getAudioTracks()[0];
    stopTrack = track.stop.bind(track);
    track.stop = () => stop();
    const settings = track.getSettings.bind(track);
    track.getSettings = () => ({
      ...settings(),
      deviceId: info.deviceId,
      sampleRate: info.sampleRate,
      channelCount: 1,
    });
    await resumeAudioContext(context);
    if (stopped) throw new Error('Microphone initialization cancelled');
    const pump = async () => {
      let acknowledged = false;
      while (!stopped) {
        try {
          // Bound the MessagePort queue as well as the native and worklet ring buffers.
          while (!stopped && inFlight >= (recording ? 20 : 6))
            await new Promise<void>((resolve) => {
              wake = resolve;
            });
          if (stopped) return;
          const bytes = await invoke<ArrayBuffer>('native_microphone_read', { id: info.id });
          if (stopped) return;
          if (
            !(bytes instanceof ArrayBuffer) ||
            bytes.byteLength < 3840 ||
            bytes.byteLength % 3840 !== 0 ||
            bytes.byteLength > (recording ? 38400 : 19200)
          )
            throw new Error('Invalid microphone packet');
          nativeLevels.set(destination.stream, pcmRms(new Float32Array(bytes)));
          if (!acknowledged) {
            const activeContext = context;
            const activeNode = node;
            if (!activeContext || !activeNode)
              throw new Error('Microphone audio graph is unavailable');
            diagnostic(
              'capture-ready',
              `input=${info.deviceId}, context=${activeContext.state}, sampleRate=${info.sampleRate}`
            );
            acknowledged = true;
          }
          inFlight += bytes.byteLength / 3840;
          const activeNode = node;
          if (!activeNode) throw new Error('Microphone worklet is unavailable');
          activeNode.port.postMessage(bytes, [bytes]);
        } catch (error) {
          if (!stopped) {
            diagnostic('capture-error', String(error));
            console.warn('Native microphone stopped', error);
            stop(true);
          }
        }
      }
    };
    node.onprocessorerror = () => {
      diagnostic('capture-error', 'AudioWorklet processor failed');
      stop(true);
    };
    void pump();
    return destination.stream;
  } catch (error) {
    diagnostic('capture-error', String(error));
    stop();
    throw error;
  }
}
