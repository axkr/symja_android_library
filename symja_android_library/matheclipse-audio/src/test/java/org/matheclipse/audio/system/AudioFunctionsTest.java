package org.matheclipse.audio.system;

import org.junit.jupiter.api.Test;

/** Audio objects, their properties, editing and measurements, and sounds. */
public class AudioFunctionsTest extends AbstractTestCase {

  @Test
  public void testAudio() {
    check("Audio({0,1,0})", //
        "Audio({0.0,1.0,0.0},SampleRate->44100)");
    check("Audio({{0.25,0.5},{0.75,1}},SampleRate->100)", //
        "Audio({{0.25,0.5},{0.75,1.0}},SampleRate->100)");
    // the samples of an integer type are its integers
    check("Audio({1200,-640},\"SignedInteger16\")", //
        "Audio({1200,-640},SignedInteger16,SampleRate->44100)");
    check("Audio(Audio({0.3,0.6},SampleRate->10))", //
        "Audio({0.3,0.6},SampleRate->10)");
    check("{AudioQ(Audio({0.2,0.4})), AudioQ(Sound(SoundNote(2))), AudioQ(7), AudioQ({0.1})}", //
        "{True,False,False,False}");
    // notes sound in two channels at 44100 Hertz
    check("{AudioQ(Audio(Sound(SoundNote(2,0.01)))), AudioChannels(Audio(Sound(SoundNote(2,0.01)))), "
        + "AudioSampleRate(Audio(Sound(SoundNote(\"Bb3\",0.01))))}", //
        "{True,2,Quantity(44100,\"Hertz\")}");
    check("AudioData(Audio(Sound(SampledSoundFunction(#^2&,3,500))))", //
        "{{1.0,4.0,9.0}}");
    // a note sound fills whole blocks of 64 samples and two more blocks
    check("{AudioLength(Audio(Sound(SoundNote(0,0.05)))), "
        + "AudioLength(Audio(Sound({SoundNote(None,0.1),SoundNote(0,0.1)})))}", //
        "{Quantity(2368,\"Samples\"),Quantity(8960,\"Samples\")}");
    // rests alone are no sound
    check("{Audio(Sound(SoundNote(None,0.25))), Duration(Sound(SoundNote(\"Rest\")))}", //
        "{Audio(Sound(SoundNote(None,0.25))),Duration(Sound(SoundNote(Rest)))}");
    // a note of more samples than a sound holds is no sound
    check("Audio(Sound(SoundNote({0,4,7},3600)))", //
        "Audio(Sound(SoundNote({0,4,7},3600)))");
    check("Audio(z)", //
        "Audio(z)");
    check("AudioLength(y)", //
        "AudioLength(y)");
  }

  @Test
  public void testAudioChannelSeparate() {
    String audio = "Audio({{0.1,0.2},{0.3,0.4},{0.5,0.6}},SampleRate->10)";
    check("Map(AudioData,AudioChannelSeparate(" + audio + "))", //
        "{{{0.1,0.2}},{{0.3,0.4}},{{0.5,0.6}}}");
    check("AudioChannelSeparate(" + audio + ",2)", //
        "Audio({0.3,0.4},SampleRate->10)");
    check("AudioChannelSeparate(" + audio + ",{3,1})", //
        "{Audio({0.5,0.6},SampleRate->10),Audio({0.1,0.2},SampleRate->10)}");
    check("AudioChannelSeparate(Audio({5,-5},\"SignedInteger8\",SampleRate->10),All)", //
        "{Audio({5,-5},SignedInteger8,SampleRate->10)}");
    // there is no such channel
    check("AudioChannelSeparate(Audio({0.1},SampleRate->10),{1,2})", //
        "AudioChannelSeparate(Audio({0.1},SampleRate->10),{1,2})");
    check("AudioChannelSeparate(7)", //
        "AudioChannelSeparate(7)");
  }

  @Test
  public void testAudioChannelCombine() {
    // the shorter one ends with silence
    check("AudioChannelCombine({Audio({{0.1,0.2},{0.3,0.4}},SampleRate->10),"
        + "Audio({0.5,0.6,0.7},SampleRate->10)})", //
        "Audio({{0.1,0.2,0.0},{0.3,0.4,0.0},{0.5,0.6,0.7}},SampleRate->10)");
    // the highest sample rate
    check("AudioChannelCombine({Audio({0.5,0.5},SampleRate->10),Audio({0.5,0.6,0.7},SampleRate->20)})", //
        "Audio({{0.5,0.5,0.5,0.5},{0.5,0.6,0.7,0.0}},SampleRate->20)");
    // the most precise sample type
    check("AudioType(AudioChannelCombine({Audio({1,2},\"SignedInteger8\",SampleRate->10),"
        + "Audio({0.5,0.6},SampleRate->10)}))", //
        "Real32");
    check("AudioSampleRate(Audio({0.5,0.6},SampleRate->Quantity(2,\"Kilohertz\")))", //
        "Quantity(2000,\"Hertz\")");
    check("a=Audio({{0.1,0.2},{0.3,0.4}},SampleRate->8);"
        + "AudioChannelCombine(AudioChannelSeparate(a))===a", //
        "True");
    check("{AudioChannelCombine({}),AudioChannelCombine({Audio({0.5},SampleRate->10),x})}", //
        "{AudioChannelCombine({}),AudioChannelCombine({Audio({0.5},SampleRate->10),x})}");
  }

  @Test
  public void testAudioProperties() {
    check("AudioData(Audio({0.25,-0.75,1}))", //
        "{{0.25,-0.75,1.0}}");
    check("{AudioData(Audio({0.25,-0.75,1,-1}),\"SignedInteger16\"), "
        + "AudioData(Audio({0.25,-0.75,1,-1}),\"SignedInteger8\")}", //
        "{{{8192,-24576,32767,-32768}},{{32,-96,127,-128}}}");
    check("AudioData(Audio(NumericArray({{1200,-640}},\"Integer16\"),\"SignedInteger16\"))", //
        "{{0.0366222,-0.0195313}}");
    check("{AudioChannels(Audio({{0.1,0.2},{0.3,0.4}})), AudioLength(Audio({0.1,0.2,0.3,0.4})), "
        + "AudioSampleRate(Audio({0.1},SampleRate->22050)), AudioType(Audio({0.1})), "
        + "AudioType(Audio({5,-5},\"SignedInteger8\"))}", //
        "{2,Quantity(4,\"Samples\"),Quantity(22050,\"Hertz\"),Real32,SignedInteger8}");
    check("{Duration(Audio(ConstantArray(0.1,30),SampleRate->10)), "
        + "Duration(Audio(ConstantArray(0.1,30),SampleRate->10),\"Milliseconds\")}", //
        "{Quantity(3.0,\"Seconds\"),Quantity(3000.0,\"Milliseconds\")}");
  }

  @Test
  public void testAudioEditing() {
    // the higher rate and the more channels win, missing channels are silent
    check("AudioJoin(Audio({0.2,0.4},SampleRate->10),Audio({{0.6},{0.8}},SampleRate->10))", //
        "Audio({{0.2,0.4,0.6},{0.0,0.0,0.8}},SampleRate->10)");
    // resampled by the normalized Lanczos kernel of 3 samples
    check("AudioJoin({Audio({0.,0.9},SampleRate->5),Audio({0.3},SampleRate->10)})", //
        "Audio({-0.0928461,0.189352,0.710648,0.992846,0.3},SampleRate->10)");
    check("AudioData(AudioJoin({Audio({0.,0.,0.,1.,0.,0.,0.},SampleRate->4),"
        + "Audio({0.},SampleRate->8)}))", //
        "{{0.0,0.00737827,0.0301123,-0.0679973,-0.133275,0.271011,0.892771,0.892771,0.271011,"
            + "-0.133275,-0.0679973,0.0301123,0.00737827,0.0,0.0}}");
    check("{AudioData(AudioPad(Audio({0.5},SampleRate->4),0.5)), "
        + "AudioData(AudioPad(Audio({0.5},SampleRate->4),{0.25,0.5},-0.1)), "
        + "AudioData(AudioPad(Audio({0.5}),Quantity(3,\"Samples\")))}", //
        "{{{0.5,0.0,0.0}},{{-0.1,0.5,-0.1,-0.1}},{{0.5,0.0,0.0,0.0}}}");
    // samples below 10^-3 are silence
    check("{AudioData(AudioTrim(Audio({0.,0.0007,0.4,-0.3,0.,0.}))), "
        + "AudioData(AudioTrim(Audio({0.001,0.4,-0.3,0.001})))}", //
        "{{{0.4,-0.3}},{{0.001,0.4,-0.3,0.001}}}");
    String five = "Audio({0.1,0.2,0.3,0.4,0.5},SampleRate->5)";
    check("{AudioData(AudioTrim(" + five + ",0.4)), AudioData(AudioTrim(" + five + ",{0.2,0.8})), "
        + "AudioData(AudioTrim(" + five + ",{-0.6,0.4}))}", //
        "{{{0.1,0.2}},{{0.2,0.3,0.4}},{{0.1,0.2}}}");
    check("AudioTrim(" + five + ",{-0.6,-0.2})", //
        "AudioTrim(Audio({0.1,0.2,0.3,0.4,0.5},SampleRate->5),{-0.6,-0.2})");
    check("{AudioData(AudioReverse(Audio({{0.1,0.2,0.3},{0.4,0.5,0.6}}))), "
        + "AudioData(AudioNormalize(Audio({{0.1,-0.4},{0.2,0.2}})))}", //
        "{{{0.3,0.2,0.1},{0.6,0.5,0.4}},{{0.25,-1.0},{0.5,0.5}}}");
    check("AudioAmplify(Audio({0.2,-0.1},SampleRate->10),3)", //
        "Audio({0.6,-0.3},SampleRate->10)");
    // the duration stays
    check("Duration(AudioPitchShift(Audio(Table(Sin(k/3.),{k,500}),SampleRate->1000),"
        + "Quantity(3,\"Semitones\")))", //
        "Quantity(0.5,\"Seconds\")");
  }

  @Test
  public void testAudioMeasurements() {
    String a = "Audio({0.5,-0.25,0.75,-1.0})";
    check("AudioMeasurements(" + a + ",{\"Max\",\"Min\",\"MaxAbs\",\"MinMax\",\"Mean\",\"Median\"})", //
        "<|Max->0.75,Min->-1.0,MaxAbs->1.0,MinMax->{-1.0,0.75},Mean->0.0,Median->0.125|>");
    check("Values(AudioMeasurements(" + a + ",{\"Power\",\"Energy\",\"RMSAmplitude\","
        + "\"StandardDeviation\",\"ZeroCrossings\"}))", //
        "{0.46875,1.875,0.684653,0.790569,3.0}");
    // the peak is the largest sample, not the largest absolute value
    check("Values(AudioMeasurements(" + a + ",{\"CrestFactor\",\"PeakToAveragePowerRatio\"}))", //
        "{1.09545,1.2}");
    check("AudioMeasurements(Audio({0.,0.,0.}),{\"CrestFactor\",\"TemporalCentroid\"})", //
        "<|CrestFactor->0.0,TemporalCentroid->0.0|>");
    // the loudness is the power to 0.67, the centroid a position in 0 ... 1
    check("Values(AudioMeasurements(" + a + ",{\"ZeroCrossingRate\",\"TemporalCentroid\","
        + "\"Loudness\"}))", //
        "{33075.0,0.744444,0.601909}");
    // a crossing through 0 is none, 10^-12 counts as 0
    check("{AudioMeasurements(Audio({0.4,0.,-0.4,10^-12,0.4}),\"ZeroCrossings\"), "
        + "AudioMeasurements(Audio({0.4,10^-6,-0.4,-10^-6,0.4}),\"ZeroCrossings\")}", //
        "{0.0,2.0}");
    // several channels are measured by their mean
    check("AudioMeasurements(Audio({{0.2,0.4},{0.6,0.}}),{\"Mean\",\"Max\"})", //
        "<|Mean->0.3,Max->0.4|>");
    check("AudioMeasurements(" + a + ",\"Variance\")", //
        "AudioMeasurements(Audio({0.5,-0.25,0.75,-1.0},SampleRate->44100),Variance)");
    check("AudioMeasurements(Audio({0.1,0.2},SampleRate->100),\"Duration\")", //
        "0.02");
    // windows of 2048 samples at 44100 Hertz, at most the audio object, every half window
    check("Normal(AudioLocalMeasurements(Audio(Range(10)/10.,SampleRate->200),\"Max\"))", //
        "{{0.0,0.5},{0.025,1.0},{0.05,1.0}}");
    check("Map(Normal,AudioLocalMeasurements(Audio(Range(16)/16.,SampleRate->400),\"Min\",\"List\"))", //
        "{{{0.0,0.0},{0.02,0.0625},{0.04,0.0}}}");
    check("With({n=Normal(AudioLocalMeasurements(Audio(Range(400)/400.,SampleRate->400),\"Max\"))},"
        + "{Length(n),Take(n,3),Last(n)})", //
        "{41,{{0.0,0.0225},{0.025,0.0475},{0.05,0.0725}},{1.0,1.0}}");
    check("With({a=Audio(Range(10)/10.,SampleRate->200)},{Head/@AudioLocalMeasurements(a,{\"Max\","
        + "\"Min\"}),Keys(AudioLocalMeasurements(a,\"Max\",\"Association\")),"
        + "Head(AudioLocalMeasurements(a,\"Max\",\"TimeSeries\"))})", //
        "{<|Max->TemporalData,Min->TemporalData|>,{Max},AudioLocalMeasurements}");
    check("Head(AudioLocalMeasurements(Audio(Range(10)/10.,SampleRate->200),\"Max\"))", //
        "TemporalData");
    String gap = "Audio(Join(ConstantArray(0.,40),ConstantArray(0.3,60),ConstantArray(0.,40)),"
        + "SampleRate->400)";
    check("{AudioIntervals(" + gap + "), AudioIntervals(" + gap + ",\"Audible\"), AudioIntervals("
        + gap + ",#Max>0.2&)}", //
        "{{{0.0875,0.2625}},{{0.0875,0.2625}},{{0.0875,0.2625}}}");
    check("Head(AudioIntervals(" + gap + ",\"Silent\"))", //
        "AudioIntervals");
    check("{Head(AudioPlot(Audio({0.1,0.4,-0.2}))), AudioPlot(x)}", //
        "{Graphics,AudioPlot(x)}");
  }

  @Test
  public void testSound() {
    // Play scales to -1 ... 1 without clipping
    check("{Play(t,{t,0,1},SampleRate->4)[[1,1]], "
        + "Play(t,{t,0,1},SampleRate->4,PlayRange->{-2,2})[[1,1]]}", //
        "{{-1.0,-0.333333,0.333333,1.0},{0.125,0.25,0.375,0.5}}");
    check("{AudioSampleRate(Play(Sin(3*t),{t,0,0.25})), "
        + "AudioLength(Play(Sin(3*t),{t,0,0.25},SampleRate->2^9))}", //
        "{Quantity(8000,\"Hertz\"),Quantity(128,\"Samples\")}");
    // the play range becomes -1 ... 0.99999, by default the range of each channel
    check("{ListPlay({2,-2,0,6,-6},PlayRange->{-4,4})[[1,1]], ListPlay({4,4})[[1,1]], "
        + "ListPlay({0.,1.})[[1,2]], ListPlay({{0,1},{2,3}})[[1,1]]}", //
        "{{0.5,-0.5,0.0,0.99999,-1.0},{0.0,0.0},8000,{{-1.0,0.99999},{-1.0,0.99999}}}");
    // the automatic play range leaves a far outlier out: the body lies between the quantiles
    // 0.175 and 0.825, a side running more than 2.5 body spans past it is cut 1.5 spans past it;
    // All keeps every sample in range. Here the body is 1 ... 5: 15 isn't cut, 15.4 and 16.5 are
    // cut at 11
    check("Table(s = ListPlay(Append(Table(N(Mod(k, 7)), {k, 0, 69}), x))[[1, 1]]; "
        + "{Max(Most(s)), Last(s)}, {x, {15.0, 15.4, 16.5}})", //
        "{{-0.2,0.99999},{0.0909091,0.99999},{0.0909091,0.99999}}");
    String spike = "d = Append(Table(Cos(k/3.0), {k, 0, 60}), 40.0);";
    check(spike + "s = ListPlay(d)[[1, 1]]; {Min(s), Max(s), Max(Most(s)), Min(Most(s))}", //
        "{-1.0,0.99999,-0.116667,-1.0}");
    check(spike + "s = ListPlay(d, PlayRange -> All)[[1, 1]]; "
        + "{Min(s), Max(s), Max(Most(s)), Min(Most(s))}", //
        "{-1.0,0.99999,-0.902479,-1.0}");
    check("d = Join({-18.0}, Table(Sin(k/5.0), {k, 1, 70})); s = ListPlay(d)[[1, 1]]; "
        + "{First(s), Min(Rest(s)), Max(Rest(s))}", //
        "{-1.0,0.0823232,0.99999}");
    // Play cuts the same way, but doesn't clip the outliers
    check("s = Play(If(0.3 < t < 0.33, 20, Cos(30*t)), {t, 0, 1}, SampleRate -> 100)[[1, 1]]; "
        + "{Min(s), Max(s), Length(s)}", //
        "{-1.0,8.53476,100}");
    check("s = Play(If(0.3 < t < 0.33, 20, Cos(30*t)), {t, 0, 1}, SampleRate -> 100, "
        + "PlayRange -> All)[[1, 1]]; {Min(s), Max(s)}", //
        "{-1.0,1.0}");
    // ListPlay::playr and Play::playr
    check("{Options(ListPlay), Options(Play, PlayRange)}", //
        "{{Epilog->{},PlayRange->Automatic,Prolog->{},SampleRate->8000},{PlayRange->Automatic}}");
    check("{ListPlay({1,2}, PlayRange -> x), Play(t, {t,0,1}, PlayRange -> {1})}", //
        "{ListPlay({1,2},PlayRange->x),Play(t,{t,0,1},PlayRange->{1})}");
    check("ListPlay({1,2}, Epilog -> {})[[1,1]]", //
        "{-1.0,0.99999}");
    check("{Duration(Sound({SoundNote(\"D\"),SoundNote(\"F#3\",0.5)})), "
        + "Duration(Sound({SoundNote(0,1),SoundNote(2,1)},4)), "
        + "AudioLength(Audio(Sound(SampledSoundFunction(Cos(#)&,50,1000))))}", //
        "{Quantity(1.5,\"Seconds\"),Quantity(4.0,\"Seconds\"),Quantity(50,\"Samples\")}");
    check("{EmitSound(Sound(SoundNote(5))), AudioCapture(), WebAudioSearch(\"rain\")}", //
        "{Null,$Failed,$Failed}");
  }
}
