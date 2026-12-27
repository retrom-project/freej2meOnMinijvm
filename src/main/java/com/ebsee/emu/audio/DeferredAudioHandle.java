package com.ebsee.emu.audio;

import java.util.LinkedList;

import org.recompile.mobile.MiniJvmAudioBackend;

/**
 * Renders expensive media away from the MIDlet thread on a single shared
 * worker queue (avoiding pthread pool exhaustion) while preserving all player
 * operations issued before the rendered handle becomes available.
 */
final class DeferredAudioHandle implements MiniJvmAudioBackend.Handle {
    interface Renderer {
        MiniJvmAudioBackend.Handle render() throws Exception;
    }

    private static final Object QUEUE_LOCK = new Object();
    private static final LinkedList<DeferredAudioHandle> QUEUE = new LinkedList<DeferredAudioHandle>();
    private static boolean workerStarted;

    private MiniJvmAudioBackend.Handle delegate;
    private final Renderer renderer;
    private boolean renderingStarted;
    private boolean startRequested;
    private boolean closed;
    private int loopCount;
    private int volume = 100;
    private long mediaTime;

    DeferredAudioHandle(final Renderer renderer) {
        this(renderer, true);
    }

    DeferredAudioHandle(final Renderer renderer, boolean prepare) {
        this.renderer = renderer;
        if (prepare) beginRendering();
    }

    private synchronized void beginRendering() {
        if (renderingStarted || closed) return;
        renderingStarted = true;
        enqueue(this);
    }

    private static void enqueue(DeferredAudioHandle task) {
        synchronized (QUEUE_LOCK) {
            QUEUE.addLast(task);
            if (!workerStarted) {
                workerStarted = true;
                Thread worker = new Thread(new Runnable() {
                    public void run() { runWorkerLoop(); }
                }, "j2me-audio-renderer");
                try { worker.setDaemon(true); } catch (Throwable ignored) { }
                worker.start();
            }
            QUEUE_LOCK.notifyAll();
        }
    }

    private static void runWorkerLoop() {
        while (true) {
            DeferredAudioHandle task;
            synchronized (QUEUE_LOCK) {
                while (QUEUE.isEmpty()) {
                    try { QUEUE_LOCK.wait(); }
                    catch (InterruptedException ignored) { return; }
                }
                task = QUEUE.removeFirst();
            }
            if (task.isClosed()) continue;
            try {
                task.install(task.renderer.render());
            } catch (Throwable failure) {
                System.out.println("[audio] asynchronous media setup failed: " + failure);
            }
        }
    }

    private synchronized boolean isClosed() {
        return closed;
    }

    private synchronized void install(MiniJvmAudioBackend.Handle rendered) {
        if (rendered == null) return;
        if (closed) {
            rendered.close();
            return;
        }
        delegate = rendered;
        delegate.setLoopCount(loopCount);
        delegate.setVolume(volume);
        delegate.setMediaTime(mediaTime);
        if (startRequested) delegate.start();
    }

    public synchronized void start() {
        startRequested = true;
        if (delegate != null) {
            delegate.start();
        } else beginRendering();
    }

    public synchronized void stop() {
        startRequested = false;
        if (delegate != null) delegate.stop();
    }

    public synchronized void close() {
        if (closed) return;
        closed = true;
        startRequested = false;
        if (delegate != null) delegate.close();
        delegate = null;
    }

    public synchronized void setLoopCount(int count) {
        loopCount = count;
        if (delegate != null) delegate.setLoopCount(count);
    }

    public synchronized long setMediaTime(long value) {
        mediaTime = value;
        return delegate == null ? value : delegate.setMediaTime(value);
    }

    public synchronized long getMediaTime() {
        return delegate == null ? mediaTime : delegate.getMediaTime();
    }

    public synchronized long getDuration() {
        return delegate == null ? -1L : delegate.getDuration();
    }

    public synchronized boolean isRunning() {
        return delegate == null ? startRequested : delegate.isRunning();
    }

    public synchronized void setVolume(int level) {
        volume = level;
        if (delegate != null) delegate.setVolume(level);
    }
}
