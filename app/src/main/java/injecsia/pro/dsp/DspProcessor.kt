package injecsia.pro.dsp

/**
 * Base contract for real-time zero-allocation DSP stages running on the audio thread.
 */
interface DspProcessor {
    fun prepare(sampleRateHz: Int, channelCount: Int)
    fun reset()
    fun processFrame(frame: DoubleArray, channelCount: Int)
}
