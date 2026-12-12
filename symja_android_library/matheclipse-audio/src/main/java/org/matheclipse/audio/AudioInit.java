package org.matheclipse.audio;

import org.matheclipse.audio.builtin.AudioAnalysisFunctions;
import org.matheclipse.audio.builtin.AudioFunctions;
import org.matheclipse.audio.builtin.MusicFunctions;
import org.matheclipse.audio.builtin.SoundFunctions;

/**
 * Installs the evaluators of the audio module: audio objects, their editing and measurement, and
 * sounds. Core declares the symbols only.
 */
public class AudioInit {

  public static void init() {
    AudioFunctions.initialize();
    AudioAnalysisFunctions.initialize();
    SoundFunctions.initialize();
    MusicFunctions.initialize();
  }

  private AudioInit() {}
}
