/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlparser.io;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Arrays;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.WillCloseWhenClosed;
import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * Detects the encoding of an XML entity from its first bytes, as described in XML 1.0 Appendix F
 * (byte order mark, the first characters <code>&lt;?xml</code> in the different encoding families
 * and the encoding declaration), and creates the decoding reader. The declaration itself is only
 * looked at for its encoding name: its syntax is checked by the scanner, which reads it again from
 * the decoded characters.
 * <p>
 * UTF-8, UTF-16, ISO-8859-1 and US-ASCII are decoded by the hand written readers of this package;
 * every other encoding the JDK supports goes through a {@link CharsetDecodingReader}.
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlEncodingDetector
{
  /** The encoding families that can be recognised without a declaration */
  public enum EFamily
  {
    /** ASCII compatible (UTF-8, ISO-8859-x, ...) or unknown */
    ASCII,
    /** UTF-16 little endian */
    UTF16LE,
    /** UTF-16 big endian */
    UTF16BE,
    /** UTF-32 little endian */
    UTF32LE,
    /** UTF-32 big endian */
    UTF32BE,
    /** EBCDIC based */
    EBCDIC
  }

  /** The result of the detection: the reader and what was found */
  @NotThreadSafe ("hands out the decoding reader")
  public static final class Result
  {
    private final Reader m_aReader;
    private final String m_sEncoding;
    private final String m_sError;

    Result (@Nullable final Reader aReader, @Nullable final String sEncoding, @Nullable final String sError)
    {
      m_aReader = aReader;
      m_sEncoding = sEncoding;
      m_sError = sError;
    }

    /**
     * @return The decoding reader or <code>null</code> if {@link #getError()} is set.
     */
    @Nullable
    public Reader getReader ()
    {
      return m_aReader;
    }

    /**
     * @return The name of the encoding used (the declared name if there was one).
     */
    @Nullable
    public String getEncoding ()
    {
      return m_sEncoding;
    }

    /**
     * @return The reason the entity cannot be decoded, or <code>null</code> if it can.
     */
    @Nullable
    public String getError ()
    {
      return m_sError;
    }
  }

  // The number of bytes read at most to find the end of the XML declaration
  private static final int MAX_DECL_BYTES = 4096;

  private XmlEncodingDetector ()
  {}

  private static int _readAtLeast (@NonNull @WillNotClose final InputStream aIS,
                                   final byte @NonNull [] aBuf,
                                   final int nHave,
                                   final int nWanted) throws IOException
  {
    int nPos = nHave;
    // reads into the whole rest of the buffer, so more than nWanted bytes may arrive
    while (nPos < nWanted)
    {
      final int nRead = aIS.read (aBuf, nPos, aBuf.length - nPos);
      if (nRead < 0)
        break;
      nPos += nRead;
    }
    return nPos;
  }

  /**
   * Decodes the bytes of the head of an entity in the given family with a trivial decoding, which
   * is enough for the ASCII characters of an XML declaration.
   */
  @NonNull
  private static String _decodeHead (final byte @NonNull [] aBuf,
                                     final int nOfs,
                                     final int nEnd,
                                     @NonNull final EFamily eFamily)
  {
    final StringBuilder aSB = new StringBuilder ();
    switch (eFamily)
    {
      case ASCII:
        for (int i = nOfs; i < nEnd; i++)
          aSB.append ((char) (aBuf[i] & 0xff));
        break;
      case UTF16LE:
        for (int i = nOfs; i + 1 < nEnd; i += 2)
          aSB.append ((char) ((aBuf[i] & 0xff) | ((aBuf[i + 1] & 0xff) << 8)));
        break;
      case UTF16BE:
        for (int i = nOfs; i + 1 < nEnd; i += 2)
          aSB.append ((char) (((aBuf[i] & 0xff) << 8) | (aBuf[i + 1] & 0xff)));
        break;
      case UTF32LE:
        for (int i = nOfs; i + 3 < nEnd; i += 4)
          aSB.append ((char) ((aBuf[i] & 0xff) | ((aBuf[i + 1] & 0xff) << 8)));
        break;
      case UTF32BE:
        for (int i = nOfs; i + 3 < nEnd; i += 4)
          aSB.append ((char) (((aBuf[i + 2] & 0xff) << 8) | (aBuf[i + 3] & 0xff)));
        break;
      case EBCDIC:
        // only to find the encoding declaration; the declared code page decodes the entity
        aSB.append (new String (aBuf, nOfs, nEnd - nOfs, Charset.forName ("IBM037")));
        break;
    }
    return aSB.toString ();
  }

  /**
   * Extracts the value of the encoding pseudo attribute from the start of an XML or text
   * declaration.
   *
   * @param sHead
   *        The decoded head of the entity, starting with <code>&lt;?xml</code>
   * @return <code>null</code> if there is no encoding declaration
   */
  @Nullable
  static String extractEncodingName (@NonNull final String sHead)
  {
    final int nDeclEnd = sHead.indexOf ("?>");
    final String sDecl = nDeclEnd < 0 ? sHead : sHead.substring (0, nDeclEnd);
    int nIdx = sDecl.indexOf ("encoding");
    // no match at 0: the head starts with "<?xml"
    while (nIdx > 0)
    {
      // must be preceded by white space
      if (sDecl.charAt (nIdx - 1) <= ' ')
      {
        int i = nIdx + 8;
        while (i < sDecl.length () && sDecl.charAt (i) <= ' ')
          i++;
        if (i < sDecl.length () && sDecl.charAt (i) == '=')
        {
          i++;
          while (i < sDecl.length () && sDecl.charAt (i) <= ' ')
            i++;
          if (i < sDecl.length ())
          {
            final char cQuote = sDecl.charAt (i);
            if (cQuote == '"' || cQuote == '\'')
            {
              final int nEnd = sDecl.indexOf (cQuote, i + 1);
              if (nEnd > i)
                return sDecl.substring (i + 1, nEnd);
            }
          }
        }
      }
      nIdx = sDecl.indexOf ("encoding", nIdx + 1);
    }
    return null;
  }

  /**
   * @param sName
   *        An encoding name
   * @return <code>true</code> if it matches the production EncName
   */
  public static boolean isValidEncName (@NonNull final String sName)
  {
    if (sName.isEmpty ())
      return false;
    final char c0 = sName.charAt (0);
    if (!((c0 >= 'a' && c0 <= 'z') || (c0 >= 'A' && c0 <= 'Z')))
      return false;
    for (int i = 1; i < sName.length (); i++)
    {
      final char c = sName.charAt (i);
      if (!((c >= 'a' && c <= 'z') ||
            (c >= 'A' && c <= 'Z') ||
            (c >= '0' && c <= '9') ||
            c == '.' ||
            c == '_' ||
            c == '-'))
        return false;
    }
    return true;
  }

  /**
   * Maps the XML encoding name to a JDK charset.
   *
   * @param sName
   *        The name from the declaration
   * @return <code>null</code> if the JDK does not know it
   */
  @Nullable
  public static Charset getCharset (@NonNull final String sName)
  {
    final String sUpper = sName.toUpperCase (Locale.ROOT);
    switch (sUpper)
    {
      case "UTF-8":
      case "UTF8":
        return StandardCharsets.UTF_8;
      case "UTF-16":
      case "UTF16":
      case "ISO-10646-UCS-2":
      case "UCS-2":
        return StandardCharsets.UTF_16;
      case "ISO-8859-1":
      case "LATIN1":
      case "ISO_8859-1":
      case "ISO8859_1":
        return StandardCharsets.ISO_8859_1;
      case "US-ASCII":
      case "ASCII":
        return StandardCharsets.US_ASCII;
      case "ISO-10646-UCS-4":
      case "UCS-4":
        return Charset.forName ("UTF-32");
      default:
        try
        {
          return Charset.forName (sName);
        }
        catch (final IllegalCharsetNameException | UnsupportedCharsetException ex)
        {
          return null;
        }
    }
  }

  private static boolean _isAsciiCompatible (@NonNull final Charset aCharset)
  {
    if (aCharset.equals (StandardCharsets.UTF_8) ||
        aCharset.equals (StandardCharsets.ISO_8859_1) ||
        aCharset.equals (StandardCharsets.US_ASCII))
      return true;
    if (!aCharset.canEncode ())
      return false;
    try
    {
      // the characters of the declaration must have their ASCII byte values, or the head
      // read as ASCII would not be what the declared encoding sees
      final byte [] aEncoded = "<?xml version=\"1.0\" encoding=\"".getBytes (aCharset);
      return Arrays.equals (aEncoded, "<?xml version=\"1.0\" encoding=\"".getBytes (StandardCharsets.US_ASCII));
    }
    catch (final RuntimeException ex)
    {
      return false;
    }
  }

  private static boolean _isUtf16Name (@NonNull final String sUpper)
  {
    return sUpper.equals ("UTF-16") ||
           sUpper.equals ("UTF16") ||
           sUpper.equals ("UTF-16LE") ||
           sUpper.equals ("UTF-16BE") ||
           sUpper.equals ("ISO-10646-UCS-2") ||
           sUpper.equals ("UCS-2");
  }

  private static boolean _isUtf32Name (@NonNull final String sUpper)
  {
    return sUpper.startsWith ("UTF-32") || sUpper.equals ("ISO-10646-UCS-4") || sUpper.equals ("UCS-4");
  }

  @NonNull
  private static Reader _createReader (@NonNull @WillCloseWhenClosed final InputStream aIS,
                                       final byte @NonNull [] aHead,
                                       final int nOfs,
                                       final int nEnd,
                                       @NonNull final Charset aCharset)
  {
    if (aCharset.equals (StandardCharsets.UTF_8))
      return new Utf8Reader (aIS, aHead, nOfs, nEnd);
    if (aCharset.equals (StandardCharsets.ISO_8859_1))
      return new SingleByteReader (aIS, aHead, nOfs, nEnd, false);
    if (aCharset.equals (StandardCharsets.US_ASCII))
      return new SingleByteReader (aIS, aHead, nOfs, nEnd, true);
    if (aCharset.equals (StandardCharsets.UTF_16BE))
      return new Utf16Reader (aIS, aHead, nOfs, nEnd, true);
    if (aCharset.equals (StandardCharsets.UTF_16LE))
      return new Utf16Reader (aIS, aHead, nOfs, nEnd, false);
    return new CharsetDecodingReader (aIS, aHead, nOfs, nEnd, aCharset);
  }

  /**
   * Detects the encoding and creates the reader.
   *
   * @param aIS
   *        The byte stream of the entity. May not be <code>null</code>.
   * @param sExternalEncoding
   *        The encoding given from outside (e.g. {@link org.xml.sax.InputSource#getEncoding()}),
   *        which takes precedence over the detection. May be <code>null</code>.
   * @param aBuffer
   *        The byte buffer to read into, which the created reader adopts (so a parser can reuse it
   *        for its documents). May not be <code>null</code>; at least 512 bytes.
   * @return The result. Never <code>null</code>; if the entity cannot be decoded its error is set.
   * @throws IOException
   *         On read error
   */
  @NonNull
  public static Result detect (@NonNull @WillCloseWhenClosed final InputStream aIS,
                               @Nullable final String sExternalEncoding,
                               final byte @NonNull [] aBuffer) throws IOException
  {
    byte [] aHead = aBuffer;
    int nLen = _readAtLeast (aIS, aHead, 0, 4);

    if (sExternalEncoding != null && !sExternalEncoding.isEmpty ())
    {
      final Charset aCharset = getCharset (sExternalEncoding);
      if (aCharset == null)
        return new Result (null, sExternalEncoding, "Unsupported encoding '" + sExternalEncoding + "'");
      int nOfs = 0;
      // external encoding information takes precedence over the detection (XML 1.0 Appendix F.2)
      // skip a BOM that matches
      if (aCharset.equals (StandardCharsets.UTF_8) &&
          nLen >= 3 &&
          (aHead[0] & 0xff) == 0xEF &&
          (aHead[1] & 0xff) == 0xBB &&
          (aHead[2] & 0xff) == 0xBF)
        nOfs = 3;
      Charset aEffective = aCharset;
      if (aCharset.equals (StandardCharsets.UTF_16))
      {
        if (nLen >= 2 && (aHead[0] & 0xff) == 0xFF && (aHead[1] & 0xff) == 0xFE)
        {
          aEffective = StandardCharsets.UTF_16LE;
          nOfs = 2;
        }
        else
        {
          aEffective = StandardCharsets.UTF_16BE;
          if (nLen >= 2 && (aHead[0] & 0xff) == 0xFE && (aHead[1] & 0xff) == 0xFF)
            nOfs = 2;
          else
            // no BOM: "<" as first character tells the byte order
            if (nLen >= 2 && aHead[0] == '<' && aHead[1] == 0)
              aEffective = StandardCharsets.UTF_16LE;
        }
      }
      return new Result (_createReader (aIS, aHead, nOfs, nLen, aEffective), sExternalEncoding, null);
    }

    final int b0 = nLen > 0 ? aHead[0] & 0xff : -1;
    final int b1 = nLen > 1 ? aHead[1] & 0xff : -1;
    final int b2 = nLen > 2 ? aHead[2] & 0xff : -1;
    final int b3 = nLen > 3 ? aHead[3] & 0xff : -1;

    // XML 1.0 Appendix F.1: first with a byte order mark, then by the encoded "<?xm"; the UTF-32
    // BOMs are tested before the UTF-16 ones because FF FE 00 00 starts with the UTF-16LE BOM;
    // anything else is treated as ASCII compatible (UTF-8 without declaration)
    EFamily eFamily = EFamily.ASCII;
    int nBOMLen = 0;
    if (b0 == 0x00 && b1 == 0x00 && b2 == 0xFE && b3 == 0xFF)
    {
      eFamily = EFamily.UTF32BE;
      nBOMLen = 4;
    }
    else
      if (b0 == 0xFF && b1 == 0xFE && b2 == 0x00 && b3 == 0x00)
      {
        eFamily = EFamily.UTF32LE;
        nBOMLen = 4;
      }
      else
        if (b0 == 0xFE && b1 == 0xFF)
        {
          eFamily = EFamily.UTF16BE;
          nBOMLen = 2;
        }
        else
          if (b0 == 0xFF && b1 == 0xFE)
          {
            eFamily = EFamily.UTF16LE;
            nBOMLen = 2;
          }
          else
            if (b0 == 0xEF && b1 == 0xBB && b2 == 0xBF)
            {
              eFamily = EFamily.ASCII;
              nBOMLen = 3;
            }
            else
              if (b0 == 0x00 && b1 == 0x00 && b2 == 0x00 && b3 == 0x3C)
                eFamily = EFamily.UTF32BE;
              else
                if (b0 == 0x3C && b1 == 0x00 && b2 == 0x00 && b3 == 0x00)
                  eFamily = EFamily.UTF32LE;
                else
                  if (b0 == 0x00 && b1 == 0x3C && b2 == 0x00 && b3 == 0x3F)
                    eFamily = EFamily.UTF16BE;
                  else
                    if (b0 == 0x3C && b1 == 0x00 && b2 == 0x3F && b3 == 0x00)
                      eFamily = EFamily.UTF16LE;
                    else
                      // "<?xm" in EBCDIC
                      if (b0 == 0x4C && b1 == 0x6F && b2 == 0xA7 && b3 == 0x94)
                        eFamily = EFamily.EBCDIC;

    // Read the declaration (if any) to find the encoding name
    String sDeclared = null;
    {
      final int nUnit = switch (eFamily)
      {
        case UTF16LE, UTF16BE -> 2;
        case UTF32LE, UTF32BE -> 4;
        default -> 1;
      };
      // Only the declaration is decoded: start with a small part of the bytes read and extend it
      // (reading more if needed) until "?>" is found or the maximum is reached
      final int nStep = 128 * nUnit;
      int nDecodeEnd = Math.min (nLen, nBOMLen + nStep);
      // decode whole code units only
      String sHead = _decodeHead (aHead, nBOMLen, nDecodeEnd - ((nDecodeEnd - nBOMLen) % nUnit), eFamily);
      // a head shorter than "<?xml" may still become a declaration once more bytes are read
      if (sHead.startsWith ("<?xml") || "<?xml".startsWith (sHead))
      {
        while (sHead.indexOf ("?>") < 0 && nDecodeEnd - nBOMLen < MAX_DECL_BYTES)
        {
          if (nDecodeEnd >= nLen)
          {
            final int nOld = nLen;
            if (nLen + nStep > aHead.length)
              // a long declaration: the reader then adopts this copy instead of the caller's buffer;
              // doubling suffices because the buffer is at least 512 bytes and nStep at most 512
              aHead = Arrays.copyOf (aHead, aHead.length * 2);
            nLen = _readAtLeast (aIS, aHead, nLen, Math.min (nLen + nStep, aHead.length));
            if (nLen == nOld)
              break;
          }
          nDecodeEnd = Math.min (nLen, nDecodeEnd + nStep);
          sHead = _decodeHead (aHead, nBOMLen, nDecodeEnd - ((nDecodeEnd - nBOMLen) % nUnit), eFamily);
        }
        // "<?xml" must be followed by white space to be a declaration
        if (sHead.length () > 5 && sHead.startsWith ("<?xml") && sHead.charAt (5) <= ' ')
        {
          sDeclared = extractEncodingName (sHead);
        }
      }
    }

    // Determine the charset
    final Charset aCharset;
    final String sEncodingName;
    if (sDeclared != null && !isValidEncName (sDeclared))
    {
      // The scanner reports the syntax error; decode with the family default so that it gets there
      sDeclared = null;
    }
    switch (eFamily)
    {
      case UTF16LE:
      case UTF16BE:
        if (sDeclared != null)
        {
          final String sUpper = sDeclared.toUpperCase (Locale.ROOT);
          if (!_isUtf16Name (sUpper))
            return new Result (null,
                               sDeclared,
                               "The encoding declaration '" +
                                          sDeclared +
                                          "' does not match the UTF-16 encoding of the entity");
        }
        aCharset = eFamily == EFamily.UTF16LE ? StandardCharsets.UTF_16LE : StandardCharsets.UTF_16BE;
        sEncodingName = sDeclared != null ? sDeclared : "UTF-16";
        break;
      case UTF32LE:
      case UTF32BE:
        if (sDeclared != null && !_isUtf32Name (sDeclared.toUpperCase (Locale.ROOT)))
          return new Result (null,
                             sDeclared,
                             "The encoding declaration '" +
                                        sDeclared +
                                        "' does not match the UTF-32 encoding of the entity");
        aCharset = Charset.forName (eFamily == EFamily.UTF32LE ? "UTF-32LE" : "UTF-32BE");
        sEncodingName = sDeclared != null ? sDeclared : "UTF-32";
        break;
      case EBCDIC:
      {
        if (sDeclared == null)
          return new Result (null, null, "An EBCDIC encoded entity needs an encoding declaration");
        final Charset aDecl = getCharset (sDeclared);
        if (aDecl == null)
          return new Result (null, sDeclared, "Unsupported encoding '" + sDeclared + "'");
        aCharset = aDecl;
        sEncodingName = sDeclared;
        break;
      }
      default:
        if (sDeclared == null)
        {
          aCharset = StandardCharsets.UTF_8;
          sEncodingName = "UTF-8";
        }
        else
        {
          final Charset aDecl = getCharset (sDeclared);
          if (aDecl == null)
            return new Result (null, sDeclared, "Unsupported encoding '" + sDeclared + "'");
          if (nBOMLen == 3)
          {
            // UTF-8 BOM
            if (!aDecl.equals (StandardCharsets.UTF_8))
              return new Result (null,
                                 sDeclared,
                                 "The encoding declaration '" +
                                            sDeclared +
                                            "' does not match the UTF-8 byte order mark of the entity");
            aCharset = StandardCharsets.UTF_8;
          }
          else
          {
            final String sUpper = sDeclared.toUpperCase (Locale.ROOT);
            // the head was read as single bytes, so the declared encoding must agree with that
            if (_isUtf16Name (sUpper) || _isUtf32Name (sUpper) || !_isAsciiCompatible (aDecl))
              return new Result (null,
                                 sDeclared,
                                 "The encoding declaration '" +
                                            sDeclared +
                                            "' does not match the actual encoding of the entity");
            aCharset = aDecl;
          }
          sEncodingName = sDeclared;
        }
        break;
    }
    return new Result (_createReader (aIS, aHead, nBOMLen, nLen, aCharset), sEncodingName, null);
  }
}
