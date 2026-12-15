package org.matheclipse.core.expression.data;

import java.io.ByteArrayInputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.Externalizable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.DataExpr;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;
import com.google.common.io.CharStreams;

/**
 * Represents an input stream wrapper.
 *
 * <p>
 * This class extends {@link DataExpr} parametrized with {@link InputStream} and implements
 * {@link Externalizable} so streams can be serialized/deserialized when required.
 *
 * <p>
 * The class provides support for both binary reads (via {@link DataInput}) and text reads (via
 * {@link Reader}). It also maintains a unique ID and an optional stream name for debugging or
 * identification purposes.
 */
public class InputStreamExpr extends DataExpr<InputStream> implements Externalizable {
  /**
   * Global counter used to assign a unique id to each stream instance.
   */
  public static AtomicInteger STREAM_COUNTER = new AtomicInteger(1);

  /**
   * Unique identifier for this stream instance.
   */
  private final int uniqueID;

  /**
   * Human readable name for the stream (for example, file name or "String").
   */
  private final String streamName;

  /**
   * Returns a {@link DataInput} for binary reads. If a {@link Reader} was previously created it is
   * closed and discarded because binary access and character access share the same underlying
   * stream resource.
   *
   * @return a {@link DataInput} view of the underlying stream
   * @throws IOException if creating or closing resources fails
   */
  private DataInput dataIn;

  /**
   * Reader for text based operation {@link S#Read}
   */
  private Reader reader;

  /**
   * Returns a {@link DataInput} for binary reads. If a {@link Reader} was previously created it is
   * closed and discarded because binary access and character access share the same underlying
   * stream resource.
   *
   * @return a {@link DataInput} view of the underlying stream
   * @throws IOException if creating or closing resources fails
   */
  public DataInput getDataInput() throws IOException {
    if (dataIn == null) {
      dataIn = new DataInputStream(fData);
      if (reader != null) {
        reader.close();
        reader = null;
      }
    }
    return dataIn;
  }

  /**
   * Returns a {@link Reader} for text reads. The method reads all remaining bytes from the
   * underlying stream using UTF-8 encoding into a string and wraps it in a {@link StringReader}.
   * Any previously created {@link DataInput} is discarded because character and binary access share
   * the same underlying {@link InputStream}.
   *
   * @return a {@link Reader} for reading text content
   * @throws IOException if reading from the underlying stream fails
   */
  public Reader getReader() throws IOException {
    if (reader == null) {
      String str = new String(fData.readAllBytes(), StandardCharsets.UTF_8);
      if (dataIn != null) {
        dataIn = null;
      } else if (startPosition == 0 && fullText == null) {
        // nothing was read before, so this is the text from the first character
        fullText = str;
      }
      reader = new PositionReader(new StringReader(str));
    }
    return reader;
  }

  /**
   * A reader which counts the characters read from it.
   */
  private static final class PositionReader extends Reader {
    private final Reader in;

    private long position;

    private long markedPosition;

    PositionReader(Reader in) {
      this.in = in;
    }

    @Override
    public int read() throws IOException {
      int c = in.read();
      if (c >= 0) {
        position++;
      }
      return c;
    }

    @Override
    public int read(char[] cbuf, int off, int len) throws IOException {
      int n = in.read(cbuf, off, len);
      if (n > 0) {
        position += n;
      }
      return n;
    }

    @Override
    public long skip(long n) throws IOException {
      long skipped = in.skip(n);
      position += skipped;
      return skipped;
    }

    @Override
    public boolean ready() throws IOException {
      return in.ready();
    }

    @Override
    public boolean markSupported() {
      return in.markSupported();
    }

    @Override
    public void mark(int readAheadLimit) throws IOException {
      in.mark(readAheadLimit);
      markedPosition = position;
    }

    @Override
    public void reset() throws IOException {
      in.reset();
      position = markedPosition;
    }

    @Override
    public void close() throws IOException {
      in.close();
    }
  }

  /**
   * The number of characters read from the start of this stream by the text reads.
   *
   * @return <code>-1</code> if the stream is not read as text
   */
  public long getStreamPosition() throws IOException {
    if (reader == null) {
      // nothing was read yet, unless the stream is read as bytes
      return dataIn == null ? startPosition : -1;
    }
    return reader instanceof PositionReader ? startPosition + ((PositionReader) reader).position
        : -1;
  }

  /**
   * The position of the first character of {@link #reader} in the stream: an index into the text
   * read as a string, so it fits in an <code>int</code>.
   */
  @SuppressFBWarnings(value = "AT_STALE_THREAD_WRITE_OF_PRIMITIVE",
      justification = "a stream is read by one evaluation thread at a time, like its reader; "
          + "only the static STREAM_COUNTER is shared between threads")
  private int startPosition;

  /**
   * The whole text of the stream from its first character, once it is known: a stream over a string
   * knows it from the start, a stream over a file once it is read as text.
   */
  private String fullText;

  /**
   * The number of characters of the stream.
   *
   * @return <code>-1</code> if the text of the stream is not known because it was read as bytes
   */
  public long textLength() throws IOException {
    if (fullText == null && reader == null && dataIn == null) {
      getReader();
    }
    return fullText == null ? -1 : fullText.length();
  }

  /**
   * Continue the text reads after the first <code>position</code> characters of the stream.
   *
   * @param position the new position; a position beyond the end moves to the end
   * @return the new position, or <code>-1</code> if the text of the stream is not known because it
   *         was read as bytes
   */
  public long setStreamPosition(long position) throws IOException {
    if (fullText == null && reader == null && dataIn == null) {
      getReader();
    }
    if (fullText == null) {
      return -1;
    }
    int newPosition = (int) Math.min(position, fullText.length());
    reader = new PositionReader(new StringReader(fullText.substring(newPosition)));
    startPosition = newPosition;
    dataIn = null;
    return newPosition;
  }

  /**
   * Put text back in front of this stream, so that the next read sees it first.
   *
   * <p>
   * <code>ReadString[stream, terminator]</code> has to look at what comes after the terminator to
   * find it, and what it looked at but did not take belongs to the next read.
   */
  public void pushBack(String rest) {
    if (reader instanceof PositionReader) {
      startPosition =
          Math.toIntExact(startPosition + ((PositionReader) reader).position - rest.length());
    }
    reader = new PositionReader(new StringReader(rest));
    dataIn = null;
  }

  public InputStreamExpr() {
    super(S.InputStream, null);
    uniqueID = STREAM_COUNTER.getAndIncrement();
    streamName = "String";
  }

  /**
   * Creates or returns a remembered {@link InputStreamExpr} for the given {@link FileExpr}.
   *
   * <p>
   * If a remembered stream exists for the file it is returned; otherwise a new
   * {@link InputStreamExpr} wrapping a {@link FileInputStream} is created and stored via the
   * provided {@link EvalEngine}.
   *
   * @param fileExpr the file expression to open
   * @param streamName the desired name of the stream (for identification)
   * @param engine the evaluation engine used to remember streams
   * @return an {@link InputStreamExpr} associated with the file
   * @throws FileNotFoundException if the file cannot be opened
   */
  public static InputStreamExpr getFromFile(final FileExpr fileExpr, String streamName,
      EvalEngine engine) throws FileNotFoundException {
    File file = fileExpr.toData();
    IExpr temp = engine.getRemember(file);
    if (temp == null || !(temp instanceof InputStreamExpr)) {
      // don't close FileInputStream here
      InputStreamExpr stream = new InputStreamExpr(new FileInputStream(file));
      engine.putRememberMap(file, stream);
      return stream;
    }
    return (InputStreamExpr) temp;
  }

  /**
   * Creates a new {@link InputStreamExpr} from a file name.
   *
   * @param fileName the file path to open
   * @param streamName the name assigned to the created stream
   * @return a new {@link InputStreamExpr} wrapping the file input stream
   * @throws FileNotFoundException if the file does not exist
   */
  public static InputStreamExpr newInstance(final String fileName, String streamName)
      throws FileNotFoundException {
    File file = new File(fileName);
    return newInstance(file, streamName);
  }

  /**
   * Creates a new {@link InputStreamExpr} from an already resolved {@link File}. This is the form
   * the built-ins use, so that the file name goes through
   * {@link org.matheclipse.core.io.FileSandbox} first.
   *
   * @param file the file to open
   * @param streamName the name assigned to the created stream
   * @return a new {@link InputStreamExpr} wrapping the file input stream
   * @throws FileNotFoundException if the file does not exist
   */
  public static InputStreamExpr newInstance(final File file, String streamName)
      throws FileNotFoundException {
    return new InputStreamExpr(new FileInputStream(file), streamName);
  }

  /**
   * Creates a new {@link InputStreamExpr} from a {@link File} and an optional {@link Reader}.
   *
   * <p>
   * If a {@link Reader} is provided it will be stored; otherwise only the underlying
   * {@link InputStream} is kept.
   *
   * @param file the file to open
   * @param streamName the name assigned to the created stream
   * @param reader an optional reader representing textual access to the file
   * @return a new {@link InputStreamExpr} wrapping the file input stream
   * @throws FileNotFoundException if the file cannot be opened
   */
  public static InputStreamExpr newInstance(final File file, String streamName, final Reader reader)
      throws FileNotFoundException {
    return new InputStreamExpr(new FileInputStream(file), streamName, reader);
  }

  /**
   * Creates a new {@link InputStreamExpr} from a {@link Reader}. The reader content is copied into
   * an in-memory {@link ByteArrayInputStream} using UTF-8 encoding. The supplied reader is then
   * reset (caller must ensure the reader supports reset).
   *
   * @param reader the reader whose entire content will be captured
   * @return a new {@link InputStreamExpr} backed by an in-memory byte array
   * @throws IOException if reading from or resetting the reader fails
   */
  public static InputStreamExpr newInstance(final Reader reader) throws IOException {
    InputStream targetStream =
        new ByteArrayInputStream(CharStreams.toString(reader).getBytes(StandardCharsets.UTF_8));
    reader.reset();
    return new InputStreamExpr(targetStream, "String", reader);
  }

  /**
   * A stream over the characters of a string, which touches no file: reading it needs no file
   * system access.
   */
  public static InputStreamExpr ofString(final String text) {
    InputStreamExpr stream =
        new InputStreamExpr(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),
            "String", new StringReader(text));
    stream.inMemory = true;
    stream.sourceText = text;
    stream.fullText = text;
    return stream;
  }

  /** The string a stream over a string reads, <code>null</code> for any other stream. */
  private String sourceText;

  /**
   * The string this stream reads, see {@link #ofString(String)}.
   *
   * @return <code>null</code> if the stream does not read a string
   */
  public String getSourceText() {
    return sourceText;
  }

  /** <code>true</code> for a stream over a string, see {@link #ofString(String)}. */
  private boolean inMemory;

  /** <code>true</code> if this stream reads a string in memory and no file. */
  public boolean isInMemory() {
    return inMemory;
  }


  /**
   * Protected constructor used to create a stream wrapper with default name {@code "String"}.
   *
   * @param value the underlying input stream
   */
  protected InputStreamExpr(final InputStream value) {
    this(value, "String");
  }

  /**
   * Protected constructor allowing to specify the stream name and an associated {@link Reader}.
   *
   * @param value the underlying input stream
   * @param streamName the name assigned to this stream
   * @param reader an associated reader (may be {@code null})
   */
  protected InputStreamExpr(final InputStream value, String streamName, final Reader reader) {
    super(S.InputStream, value);
    this.uniqueID = STREAM_COUNTER.getAndIncrement();
    this.streamName = streamName;
    this.reader = reader == null ? null : new PositionReader(reader);
  }

  /**
   * Protected constructor allowing to specify the stream name.
   *
   * @param value the underlying input stream
   * @param streamName the name assigned to this stream
   */
  protected InputStreamExpr(final InputStream value, String streamName) {
    super(S.InputStream, value);
    this.uniqueID = STREAM_COUNTER.getAndIncrement();
    this.streamName = streamName;
  }

  /**
   * Two streams are considered equal if their underlying {@link InputStream} objects are equal.
   *
   * @param obj the object to compare with
   * @return {@code true} if the other object is the same instance or wraps an equal input stream
   */
  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof InputStreamExpr) {
      return fData.equals(((InputStreamExpr) obj).fData);
    }
    return false;
  }

  /**
   * Returns the human readable stream name.
   *
   * @return the stream name
   */
  public String getStreamName() {
    return streamName;
  }

  @Override
  public int hashCode() {
    return (fData == null) ? 353 : 353 + fData.hashCode();
  }

  @Override
  public int hierarchy() {
    return INPUTSTREAMEXPRID;
  }

  /**
   * Closes any associated {@link Reader} and the underlying {@link InputStream}.
   *
   * @throws IOException if closing the resources fails
   */
  public void close() throws IOException {
    if (reader != null) {
      reader.close();
      reader = null;
    }
    fData.close();
  }

  /**
   * Creates a shallow copy of this expression. The returned instance wraps the same underlying
   * {@link InputStream} reference.
   *
   * @return a new {@link InputStreamExpr} that wraps the same input stream
   */
  @Override
  public IExpr copy() {
    return new InputStreamExpr(fData);
  }

  @Override
  public String toString() {
    return fHead + "[" + "Name: " + streamName + " Unique-ID: " + uniqueID + "]";
  }

  @Override
  public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
    fData = (InputStream) in.readObject();
  }

  @Override
  public void writeExternal(ObjectOutput output) throws IOException {
    output.writeObject(fData);
  }
}
