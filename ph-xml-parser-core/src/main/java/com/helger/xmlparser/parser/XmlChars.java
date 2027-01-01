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
package com.helger.xmlparser.parser;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;

/**
 * Character classes of XML 1.0 (Fifth Edition) and Namespaces in XML 1.0 (Third Edition). The
 * checks of the hot loops use the ASCII flag table {@link #ASCII_FLAGS}; everything else is a range
 * check or a bit set lookup for the Basic Multilingual Plane. The name checks also exist for the
 * name rules of XML 1.0 (Fourth Edition), Appendix B ({@link EXmlNameRules}), which the JDK parser
 * applies; both rules agree on all ASCII characters. The name rules of XML 1.1 are those of the 5th
 * edition; {@link #isXml11Char(int)} is production [2] of XML 1.1 (the stop tables of XML 1.1
 * documents are in {@link Xml11Chars}).
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlChars
{
  /** ASCII flag: the character may start a name (without the colon) */
  public static final byte F_NAME_START = 0x01;
  /** ASCII flag: the character may occur in a name (without the colon) */
  public static final byte F_NAME = 0x02;
  /** ASCII flag: white space (#x20, #x9, #xD, #xA) */
  public static final byte F_WS = 0x04;
  /**
   * ASCII flag: the character ends or interrupts a run of plain character data in content
   * (<code>&lt;</code>, <code>&amp;</code>, <code>]</code>, CR, LF and every invalid control
   * character)
   */
  public static final byte F_TEXT_SPECIAL = 0x08;
  /**
   * ASCII flag: the character interrupts a run of plain characters in an attribute value
   * (<code>&lt;</code>, <code>&amp;</code>, both quotes, TAB, CR, LF and every invalid control
   * character)
   */
  public static final byte F_ATTR_SPECIAL = 0x10;
  /** ASCII flag: a public ID character */
  public static final byte F_PUBID = 0x20;
  /** ASCII flag: not an XML character at all */
  public static final byte F_INVALID = 0x40;

  /** The flags of all ASCII characters */
  public static final byte [] ASCII_FLAGS = new byte [128];

  /**
   * For every UTF-16 code unit: non-zero if it ends a run of plain character data in content:
   * markup characters (<code>&lt; &amp; ]</code>), CR and LF, every character that is not allowed
   * (controls, U+FFFE, U+FFFF) and all surrogates (which need a pair check). One table lookup per
   * character in the hottest loop of the scanner.
   */
  public static final byte [] TEXT_STOP = new byte [65536];
  /**
   * For every UTF-16 code unit: non-zero if it ends a run of plain characters in an attribute
   * value: <code>&lt; &amp;</code>, both quotes, TAB, CR, LF, everything not allowed and all
   * surrogates.
   */
  public static final byte [] ATTR_STOP = new byte [65536];

  // One bit per BMP character
  private static final long [] BMP_NAME_START_5 = new long [1024];
  private static final long [] BMP_NAME_5 = new long [1024];
  // The same for the name rules of XML 1.0 (Fourth Edition), Appendix B
  private static final long [] BMP_NAME_START_4 = new long [1024];
  private static final long [] BMP_NAME_4 = new long [1024];

  // Production [85] BaseChar of XML 1.0 (Fourth Edition) Appendix B: pairs of first and last
  // character
  private static final int [] FOURTH_BASE_CHAR = { 0x0041,
                                                   0x005A,
                                                   0x0061,
                                                   0x007A,
                                                   0x00C0,
                                                   0x00D6,
                                                   0x00D8,
                                                   0x00F6,
                                                   0x00F8,
                                                   0x00FF,
                                                   0x0100,
                                                   0x0131,
                                                   0x0134,
                                                   0x013E,
                                                   0x0141,
                                                   0x0148,
                                                   0x014A,
                                                   0x017E,
                                                   0x0180,
                                                   0x01C3,
                                                   0x01CD,
                                                   0x01F0,
                                                   0x01F4,
                                                   0x01F5,
                                                   0x01FA,
                                                   0x0217,
                                                   0x0250,
                                                   0x02A8,
                                                   0x02BB,
                                                   0x02C1,
                                                   0x0386,
                                                   0x0386,
                                                   0x0388,
                                                   0x038A,
                                                   0x038C,
                                                   0x038C,
                                                   0x038E,
                                                   0x03A1,
                                                   0x03A3,
                                                   0x03CE,
                                                   0x03D0,
                                                   0x03D6,
                                                   0x03DA,
                                                   0x03DA,
                                                   0x03DC,
                                                   0x03DC,
                                                   0x03DE,
                                                   0x03DE,
                                                   0x03E0,
                                                   0x03E0,
                                                   0x03E2,
                                                   0x03F3,
                                                   0x0401,
                                                   0x040C,
                                                   0x040E,
                                                   0x044F,
                                                   0x0451,
                                                   0x045C,
                                                   0x045E,
                                                   0x0481,
                                                   0x0490,
                                                   0x04C4,
                                                   0x04C7,
                                                   0x04C8,
                                                   0x04CB,
                                                   0x04CC,
                                                   0x04D0,
                                                   0x04EB,
                                                   0x04EE,
                                                   0x04F5,
                                                   0x04F8,
                                                   0x04F9,
                                                   0x0531,
                                                   0x0556,
                                                   0x0559,
                                                   0x0559,
                                                   0x0561,
                                                   0x0586,
                                                   0x05D0,
                                                   0x05EA,
                                                   0x05F0,
                                                   0x05F2,
                                                   0x0621,
                                                   0x063A,
                                                   0x0641,
                                                   0x064A,
                                                   0x0671,
                                                   0x06B7,
                                                   0x06BA,
                                                   0x06BE,
                                                   0x06C0,
                                                   0x06CE,
                                                   0x06D0,
                                                   0x06D3,
                                                   0x06D5,
                                                   0x06D5,
                                                   0x06E5,
                                                   0x06E6,
                                                   0x0905,
                                                   0x0939,
                                                   0x093D,
                                                   0x093D,
                                                   0x0958,
                                                   0x0961,
                                                   0x0985,
                                                   0x098C,
                                                   0x098F,
                                                   0x0990,
                                                   0x0993,
                                                   0x09A8,
                                                   0x09AA,
                                                   0x09B0,
                                                   0x09B2,
                                                   0x09B2,
                                                   0x09B6,
                                                   0x09B9,
                                                   0x09DC,
                                                   0x09DD,
                                                   0x09DF,
                                                   0x09E1,
                                                   0x09F0,
                                                   0x09F1,
                                                   0x0A05,
                                                   0x0A0A,
                                                   0x0A0F,
                                                   0x0A10,
                                                   0x0A13,
                                                   0x0A28,
                                                   0x0A2A,
                                                   0x0A30,
                                                   0x0A32,
                                                   0x0A33,
                                                   0x0A35,
                                                   0x0A36,
                                                   0x0A38,
                                                   0x0A39,
                                                   0x0A59,
                                                   0x0A5C,
                                                   0x0A5E,
                                                   0x0A5E,
                                                   0x0A72,
                                                   0x0A74,
                                                   0x0A85,
                                                   0x0A8B,
                                                   0x0A8D,
                                                   0x0A8D,
                                                   0x0A8F,
                                                   0x0A91,
                                                   0x0A93,
                                                   0x0AA8,
                                                   0x0AAA,
                                                   0x0AB0,
                                                   0x0AB2,
                                                   0x0AB3,
                                                   0x0AB5,
                                                   0x0AB9,
                                                   0x0ABD,
                                                   0x0ABD,
                                                   0x0AE0,
                                                   0x0AE0,
                                                   0x0B05,
                                                   0x0B0C,
                                                   0x0B0F,
                                                   0x0B10,
                                                   0x0B13,
                                                   0x0B28,
                                                   0x0B2A,
                                                   0x0B30,
                                                   0x0B32,
                                                   0x0B33,
                                                   0x0B36,
                                                   0x0B39,
                                                   0x0B3D,
                                                   0x0B3D,
                                                   0x0B5C,
                                                   0x0B5D,
                                                   0x0B5F,
                                                   0x0B61,
                                                   0x0B85,
                                                   0x0B8A,
                                                   0x0B8E,
                                                   0x0B90,
                                                   0x0B92,
                                                   0x0B95,
                                                   0x0B99,
                                                   0x0B9A,
                                                   0x0B9C,
                                                   0x0B9C,
                                                   0x0B9E,
                                                   0x0B9F,
                                                   0x0BA3,
                                                   0x0BA4,
                                                   0x0BA8,
                                                   0x0BAA,
                                                   0x0BAE,
                                                   0x0BB5,
                                                   0x0BB7,
                                                   0x0BB9,
                                                   0x0C05,
                                                   0x0C0C,
                                                   0x0C0E,
                                                   0x0C10,
                                                   0x0C12,
                                                   0x0C28,
                                                   0x0C2A,
                                                   0x0C33,
                                                   0x0C35,
                                                   0x0C39,
                                                   0x0C60,
                                                   0x0C61,
                                                   0x0C85,
                                                   0x0C8C,
                                                   0x0C8E,
                                                   0x0C90,
                                                   0x0C92,
                                                   0x0CA8,
                                                   0x0CAA,
                                                   0x0CB3,
                                                   0x0CB5,
                                                   0x0CB9,
                                                   0x0CDE,
                                                   0x0CDE,
                                                   0x0CE0,
                                                   0x0CE1,
                                                   0x0D05,
                                                   0x0D0C,
                                                   0x0D0E,
                                                   0x0D10,
                                                   0x0D12,
                                                   0x0D28,
                                                   0x0D2A,
                                                   0x0D39,
                                                   0x0D60,
                                                   0x0D61,
                                                   0x0E01,
                                                   0x0E2E,
                                                   0x0E30,
                                                   0x0E30,
                                                   0x0E32,
                                                   0x0E33,
                                                   0x0E40,
                                                   0x0E45,
                                                   0x0E81,
                                                   0x0E82,
                                                   0x0E84,
                                                   0x0E84,
                                                   0x0E87,
                                                   0x0E88,
                                                   0x0E8A,
                                                   0x0E8A,
                                                   0x0E8D,
                                                   0x0E8D,
                                                   0x0E94,
                                                   0x0E97,
                                                   0x0E99,
                                                   0x0E9F,
                                                   0x0EA1,
                                                   0x0EA3,
                                                   0x0EA5,
                                                   0x0EA5,
                                                   0x0EA7,
                                                   0x0EA7,
                                                   0x0EAA,
                                                   0x0EAB,
                                                   0x0EAD,
                                                   0x0EAE,
                                                   0x0EB0,
                                                   0x0EB0,
                                                   0x0EB2,
                                                   0x0EB3,
                                                   0x0EBD,
                                                   0x0EBD,
                                                   0x0EC0,
                                                   0x0EC4,
                                                   0x0F40,
                                                   0x0F47,
                                                   0x0F49,
                                                   0x0F69,
                                                   0x10A0,
                                                   0x10C5,
                                                   0x10D0,
                                                   0x10F6,
                                                   0x1100,
                                                   0x1100,
                                                   0x1102,
                                                   0x1103,
                                                   0x1105,
                                                   0x1107,
                                                   0x1109,
                                                   0x1109,
                                                   0x110B,
                                                   0x110C,
                                                   0x110E,
                                                   0x1112,
                                                   0x113C,
                                                   0x113C,
                                                   0x113E,
                                                   0x113E,
                                                   0x1140,
                                                   0x1140,
                                                   0x114C,
                                                   0x114C,
                                                   0x114E,
                                                   0x114E,
                                                   0x1150,
                                                   0x1150,
                                                   0x1154,
                                                   0x1155,
                                                   0x1159,
                                                   0x1159,
                                                   0x115F,
                                                   0x1161,
                                                   0x1163,
                                                   0x1163,
                                                   0x1165,
                                                   0x1165,
                                                   0x1167,
                                                   0x1167,
                                                   0x1169,
                                                   0x1169,
                                                   0x116D,
                                                   0x116E,
                                                   0x1172,
                                                   0x1173,
                                                   0x1175,
                                                   0x1175,
                                                   0x119E,
                                                   0x119E,
                                                   0x11A8,
                                                   0x11A8,
                                                   0x11AB,
                                                   0x11AB,
                                                   0x11AE,
                                                   0x11AF,
                                                   0x11B7,
                                                   0x11B8,
                                                   0x11BA,
                                                   0x11BA,
                                                   0x11BC,
                                                   0x11C2,
                                                   0x11EB,
                                                   0x11EB,
                                                   0x11F0,
                                                   0x11F0,
                                                   0x11F9,
                                                   0x11F9,
                                                   0x1E00,
                                                   0x1E9B,
                                                   0x1EA0,
                                                   0x1EF9,
                                                   0x1F00,
                                                   0x1F15,
                                                   0x1F18,
                                                   0x1F1D,
                                                   0x1F20,
                                                   0x1F45,
                                                   0x1F48,
                                                   0x1F4D,
                                                   0x1F50,
                                                   0x1F57,
                                                   0x1F59,
                                                   0x1F59,
                                                   0x1F5B,
                                                   0x1F5B,
                                                   0x1F5D,
                                                   0x1F5D,
                                                   0x1F5F,
                                                   0x1F7D,
                                                   0x1F80,
                                                   0x1FB4,
                                                   0x1FB6,
                                                   0x1FBC,
                                                   0x1FBE,
                                                   0x1FBE,
                                                   0x1FC2,
                                                   0x1FC4,
                                                   0x1FC6,
                                                   0x1FCC,
                                                   0x1FD0,
                                                   0x1FD3,
                                                   0x1FD6,
                                                   0x1FDB,
                                                   0x1FE0,
                                                   0x1FEC,
                                                   0x1FF2,
                                                   0x1FF4,
                                                   0x1FF6,
                                                   0x1FFC,
                                                   0x2126,
                                                   0x2126,
                                                   0x212A,
                                                   0x212B,
                                                   0x212E,
                                                   0x212E,
                                                   0x2180,
                                                   0x2182,
                                                   0x3041,
                                                   0x3094,
                                                   0x30A1,
                                                   0x30FA,
                                                   0x3105,
                                                   0x312C,
                                                   0xAC00,
                                                   0xD7A3 };

  // Production [86] Ideographic of XML 1.0 (Fourth Edition) Appendix B: pairs of first and last
  // character
  private static final int [] FOURTH_IDEOGRAPHIC = { 0x4E00, 0x9FA5, 0x3007, 0x3007, 0x3021, 0x3029 };

  // Production [87] CombiningChar of XML 1.0 (Fourth Edition) Appendix B: pairs of first and last
  // character
  private static final int [] FOURTH_COMBINING_CHAR = { 0x0300,
                                                        0x0345,
                                                        0x0360,
                                                        0x0361,
                                                        0x0483,
                                                        0x0486,
                                                        0x0591,
                                                        0x05A1,
                                                        0x05A3,
                                                        0x05B9,
                                                        0x05BB,
                                                        0x05BD,
                                                        0x05BF,
                                                        0x05BF,
                                                        0x05C1,
                                                        0x05C2,
                                                        0x05C4,
                                                        0x05C4,
                                                        0x064B,
                                                        0x0652,
                                                        0x0670,
                                                        0x0670,
                                                        0x06D6,
                                                        0x06DC,
                                                        0x06DD,
                                                        0x06DF,
                                                        0x06E0,
                                                        0x06E4,
                                                        0x06E7,
                                                        0x06E8,
                                                        0x06EA,
                                                        0x06ED,
                                                        0x0901,
                                                        0x0903,
                                                        0x093C,
                                                        0x093C,
                                                        0x093E,
                                                        0x094C,
                                                        0x094D,
                                                        0x094D,
                                                        0x0951,
                                                        0x0954,
                                                        0x0962,
                                                        0x0963,
                                                        0x0981,
                                                        0x0983,
                                                        0x09BC,
                                                        0x09BC,
                                                        0x09BE,
                                                        0x09BE,
                                                        0x09BF,
                                                        0x09BF,
                                                        0x09C0,
                                                        0x09C4,
                                                        0x09C7,
                                                        0x09C8,
                                                        0x09CB,
                                                        0x09CD,
                                                        0x09D7,
                                                        0x09D7,
                                                        0x09E2,
                                                        0x09E3,
                                                        0x0A02,
                                                        0x0A02,
                                                        0x0A3C,
                                                        0x0A3C,
                                                        0x0A3E,
                                                        0x0A3E,
                                                        0x0A3F,
                                                        0x0A3F,
                                                        0x0A40,
                                                        0x0A42,
                                                        0x0A47,
                                                        0x0A48,
                                                        0x0A4B,
                                                        0x0A4D,
                                                        0x0A70,
                                                        0x0A71,
                                                        0x0A81,
                                                        0x0A83,
                                                        0x0ABC,
                                                        0x0ABC,
                                                        0x0ABE,
                                                        0x0AC5,
                                                        0x0AC7,
                                                        0x0AC9,
                                                        0x0ACB,
                                                        0x0ACD,
                                                        0x0B01,
                                                        0x0B03,
                                                        0x0B3C,
                                                        0x0B3C,
                                                        0x0B3E,
                                                        0x0B43,
                                                        0x0B47,
                                                        0x0B48,
                                                        0x0B4B,
                                                        0x0B4D,
                                                        0x0B56,
                                                        0x0B57,
                                                        0x0B82,
                                                        0x0B83,
                                                        0x0BBE,
                                                        0x0BC2,
                                                        0x0BC6,
                                                        0x0BC8,
                                                        0x0BCA,
                                                        0x0BCD,
                                                        0x0BD7,
                                                        0x0BD7,
                                                        0x0C01,
                                                        0x0C03,
                                                        0x0C3E,
                                                        0x0C44,
                                                        0x0C46,
                                                        0x0C48,
                                                        0x0C4A,
                                                        0x0C4D,
                                                        0x0C55,
                                                        0x0C56,
                                                        0x0C82,
                                                        0x0C83,
                                                        0x0CBE,
                                                        0x0CC4,
                                                        0x0CC6,
                                                        0x0CC8,
                                                        0x0CCA,
                                                        0x0CCD,
                                                        0x0CD5,
                                                        0x0CD6,
                                                        0x0D02,
                                                        0x0D03,
                                                        0x0D3E,
                                                        0x0D43,
                                                        0x0D46,
                                                        0x0D48,
                                                        0x0D4A,
                                                        0x0D4D,
                                                        0x0D57,
                                                        0x0D57,
                                                        0x0E31,
                                                        0x0E31,
                                                        0x0E34,
                                                        0x0E3A,
                                                        0x0E47,
                                                        0x0E4E,
                                                        0x0EB1,
                                                        0x0EB1,
                                                        0x0EB4,
                                                        0x0EB9,
                                                        0x0EBB,
                                                        0x0EBC,
                                                        0x0EC8,
                                                        0x0ECD,
                                                        0x0F18,
                                                        0x0F19,
                                                        0x0F35,
                                                        0x0F35,
                                                        0x0F37,
                                                        0x0F37,
                                                        0x0F39,
                                                        0x0F39,
                                                        0x0F3E,
                                                        0x0F3E,
                                                        0x0F3F,
                                                        0x0F3F,
                                                        0x0F71,
                                                        0x0F84,
                                                        0x0F86,
                                                        0x0F8B,
                                                        0x0F90,
                                                        0x0F95,
                                                        0x0F97,
                                                        0x0F97,
                                                        0x0F99,
                                                        0x0FAD,
                                                        0x0FB1,
                                                        0x0FB7,
                                                        0x0FB9,
                                                        0x0FB9,
                                                        0x20D0,
                                                        0x20DC,
                                                        0x20E1,
                                                        0x20E1,
                                                        0x302A,
                                                        0x302F,
                                                        0x3099,
                                                        0x3099,
                                                        0x309A,
                                                        0x309A };

  // Production [88] Digit of XML 1.0 (Fourth Edition) Appendix B: pairs of first and last character
  private static final int [] FOURTH_DIGIT = { 0x0030,
                                               0x0039,
                                               0x0660,
                                               0x0669,
                                               0x06F0,
                                               0x06F9,
                                               0x0966,
                                               0x096F,
                                               0x09E6,
                                               0x09EF,
                                               0x0A66,
                                               0x0A6F,
                                               0x0AE6,
                                               0x0AEF,
                                               0x0B66,
                                               0x0B6F,
                                               0x0BE7,
                                               0x0BEF,
                                               0x0C66,
                                               0x0C6F,
                                               0x0CE6,
                                               0x0CEF,
                                               0x0D66,
                                               0x0D6F,
                                               0x0E50,
                                               0x0E59,
                                               0x0ED0,
                                               0x0ED9,
                                               0x0F20,
                                               0x0F29 };

  // Production [89] Extender of XML 1.0 (Fourth Edition) Appendix B: pairs of first and last
  // character
  private static final int [] FOURTH_EXTENDER = { 0x00B7,
                                                  0x00B7,
                                                  0x02D0,
                                                  0x02D0,
                                                  0x02D1,
                                                  0x02D1,
                                                  0x0387,
                                                  0x0387,
                                                  0x0640,
                                                  0x0640,
                                                  0x0E46,
                                                  0x0E46,
                                                  0x0EC6,
                                                  0x0EC6,
                                                  0x3005,
                                                  0x3005,
                                                  0x3031,
                                                  0x3035,
                                                  0x309D,
                                                  0x309E,
                                                  0x30FC,
                                                  0x30FE };

  private static void _setRange (final long @NonNull [] aBits, final int nFrom, final int nToInclusive)
  {
    for (int i = nFrom; i <= nToInclusive; i++)
      aBits[i >>> 6] |= 1L << (i & 63);
  }

  private static void _setRanges (final long @NonNull [] aBits, final int @NonNull [] aRanges)
  {
    for (int i = 0; i < aRanges.length; i += 2)
      _setRange (aBits, aRanges[i], aRanges[i + 1]);
  }

  static
  {
    for (int i = 0; i < 0x20; i++)
      ASCII_FLAGS[i] = F_INVALID | F_TEXT_SPECIAL | F_ATTR_SPECIAL;
    // TAB is plain text in content, but becomes a space in attribute values (section 3.3.3)
    ASCII_FLAGS['\t'] = F_WS | F_ATTR_SPECIAL;
    ASCII_FLAGS['\n'] = F_WS | F_TEXT_SPECIAL | F_ATTR_SPECIAL | F_PUBID;
    ASCII_FLAGS['\r'] = F_WS | F_TEXT_SPECIAL | F_ATTR_SPECIAL | F_PUBID;
    ASCII_FLAGS[' '] = F_WS | F_PUBID;
    for (int c = 'a'; c <= 'z'; c++)
      ASCII_FLAGS[c] = F_NAME_START | F_NAME | F_PUBID;
    for (int c = 'A'; c <= 'Z'; c++)
      ASCII_FLAGS[c] = F_NAME_START | F_NAME | F_PUBID;
    for (int c = '0'; c <= '9'; c++)
      ASCII_FLAGS[c] = F_NAME | F_PUBID;
    ASCII_FLAGS['_'] = F_NAME_START | F_NAME | F_PUBID;
    ASCII_FLAGS['-'] = F_NAME | F_PUBID;
    ASCII_FLAGS['.'] = F_NAME | F_PUBID;
    for (final char c : "'()+,/:=?;!*#@$%".toCharArray ())
      ASCII_FLAGS[c] |= F_PUBID;
    ASCII_FLAGS['<'] |= F_TEXT_SPECIAL | F_ATTR_SPECIAL;
    ASCII_FLAGS['&'] |= F_TEXT_SPECIAL | F_ATTR_SPECIAL;
    // ']' only to detect "]]>", which is not allowed in content (section 2.4)
    ASCII_FLAGS[']'] |= F_TEXT_SPECIAL;
    ASCII_FLAGS['"'] |= F_ATTR_SPECIAL;
    ASCII_FLAGS['\''] |= F_ATTR_SPECIAL;

    for (int c = 0; c < 128; c++)
    {
      if ((ASCII_FLAGS[c] & F_TEXT_SPECIAL) != 0)
        TEXT_STOP[c] = 1;
      if ((ASCII_FLAGS[c] & F_ATTR_SPECIAL) != 0)
        ATTR_STOP[c] = 1;
    }
    for (int c = 0xD800; c <= 0xDFFF; c++)
    {
      TEXT_STOP[c] = 1;
      ATTR_STOP[c] = 1;
    }
    TEXT_STOP[0xFFFE] = 1;
    TEXT_STOP[0xFFFF] = 1;
    ATTR_STOP[0xFFFE] = 1;
    ATTR_STOP[0xFFFF] = 1;

    // NameStartChar without ":" (XML 1.0 5th edition, production [4])
    for (int c = 0; c < 128; c++)
      if ((ASCII_FLAGS[c] & F_NAME_START) != 0)
        _setRange (BMP_NAME_START_5, c, c);
    _setRange (BMP_NAME_START_5, 0xC0, 0xD6);
    _setRange (BMP_NAME_START_5, 0xD8, 0xF6);
    _setRange (BMP_NAME_START_5, 0xF8, 0x2FF);
    _setRange (BMP_NAME_START_5, 0x370, 0x37D);
    _setRange (BMP_NAME_START_5, 0x37F, 0x1FFF);
    _setRange (BMP_NAME_START_5, 0x200C, 0x200D);
    _setRange (BMP_NAME_START_5, 0x2070, 0x218F);
    _setRange (BMP_NAME_START_5, 0x2C00, 0x2FEF);
    _setRange (BMP_NAME_START_5, 0x3001, 0xD7FF);
    _setRange (BMP_NAME_START_5, 0xF900, 0xFDCF);
    _setRange (BMP_NAME_START_5, 0xFDF0, 0xFFFD);
    // NameChar without ":" (production [4a])
    System.arraycopy (BMP_NAME_START_5, 0, BMP_NAME_5, 0, BMP_NAME_5.length);
    for (int c = 0; c < 128; c++)
      if ((ASCII_FLAGS[c] & F_NAME) != 0)
        _setRange (BMP_NAME_5, c, c);
    _setRange (BMP_NAME_5, 0xB7, 0xB7);
    _setRange (BMP_NAME_5, 0x300, 0x36F);
    _setRange (BMP_NAME_5, 0x203F, 0x2040);

    // Fourth edition: Letter ::= BaseChar | Ideographic (production [84]); the name start
    // characters without ":" are Letter and "_", the name characters add Digit, ".", "-",
    // CombiningChar and Extender (productions [4] and [5] of the fourth edition)
    _setRanges (BMP_NAME_START_4, FOURTH_BASE_CHAR);
    _setRanges (BMP_NAME_START_4, FOURTH_IDEOGRAPHIC);
    _setRange (BMP_NAME_START_4, '_', '_');
    System.arraycopy (BMP_NAME_START_4, 0, BMP_NAME_4, 0, BMP_NAME_4.length);
    _setRanges (BMP_NAME_4, FOURTH_DIGIT);
    _setRange (BMP_NAME_4, '.', '.');
    _setRange (BMP_NAME_4, '-', '-');
    _setRanges (BMP_NAME_4, FOURTH_COMBINING_CHAR);
    _setRanges (BMP_NAME_4, FOURTH_EXTENDER);
  }

  private XmlChars ()
  {}

  /**
   * @param c
   *        The character to check. May be any UTF-16 code unit.
   * @return <code>true</code> if it is white space as defined by production [3].
   */
  public static boolean isWS (final int c)
  {
    return c == 0x20 || c == 0x0A || c == 0x09 || c == 0x0D;
  }

  /**
   * @param c
   *        A BMP character (not a surrogate)
   * @param eRules
   *        The name rules to apply. May not be <code>null</code>.
   * @return <code>true</code> if the character may start an NCName (a name without colon) under the
   *         given rules.
   */
  public static boolean isNCNameStartChar (final int c, @NonNull final EXmlNameRules eRules)
  {
    final long [] aBits = eRules == EXmlNameRules.FIFTH_EDITION ? BMP_NAME_START_5 : BMP_NAME_START_4;
    return (aBits[c >>> 6] & (1L << (c & 63))) != 0;
  }

  /**
   * @param c
   *        A BMP character (not a surrogate)
   * @param eRules
   *        The name rules to apply. May not be <code>null</code>.
   * @return <code>true</code> if the character may occur in an NCName (a name without colon) under
   *         the given rules.
   */
  public static boolean isNCNameChar (final int c, @NonNull final EXmlNameRules eRules)
  {
    final long [] aBits = eRules == EXmlNameRules.FIFTH_EDITION ? BMP_NAME_5 : BMP_NAME_4;
    return (aBits[c >>> 6] & (1L << (c & 63))) != 0;
  }

  /**
   * @param nCodePoint
   *        A code point
   * @param eRules
   *        The name rules to apply. May not be <code>null</code>.
   * @return <code>true</code> if the code point may start a name (colon included) under the given
   *         rules.
   */
  public static boolean isNameStartCodePoint (final int nCodePoint, @NonNull final EXmlNameRules eRules)
  {
    if (nCodePoint < 0x10000)
      return nCodePoint == ':' || isNCNameStartChar (nCodePoint, eRules);
    // [#x10000-#xEFFFF] of production [4] of the fifth edition; none in the fourth edition
    return eRules.isSupplementaryNameCharAllowed () && nCodePoint <= 0xEFFFF;
  }

  /**
   * @param nCodePoint
   *        A code point
   * @param eRules
   *        The name rules to apply. May not be <code>null</code>.
   * @return <code>true</code> if the code point may occur in a name (colon included) under the
   *         given rules.
   */
  public static boolean isNameCodePoint (final int nCodePoint, @NonNull final EXmlNameRules eRules)
  {
    if (nCodePoint < 0x10000)
      return nCodePoint == ':' || isNCNameChar (nCodePoint, eRules);
    return eRules.isSupplementaryNameCharAllowed () && nCodePoint <= 0xEFFFF;
  }

  /**
   * @param nCodePoint
   *        A code point
   * @return <code>true</code> if it is a legal XML 1.0 character (production [2]).
   */
  public static boolean isXmlChar (final int nCodePoint)
  {
    if (nCodePoint < 0x20)
      return nCodePoint == 0x9 || nCodePoint == 0xA || nCodePoint == 0xD;
    if (nCodePoint < 0xD800)
      return true;
    if (nCodePoint < 0xE000)
      return false;
    if (nCodePoint < 0x10000)
      return nCodePoint != 0xFFFE && nCodePoint != 0xFFFF;
    return nCodePoint <= 0x10FFFF;
  }

  /**
   * @param nCodePoint
   *        A code point
   * @return <code>true</code> if it is a legal XML 1.1 character (XML 1.1 production [2]): every
   *         code point except #x0, the surrogates, #xFFFE and #xFFFF. The restricted characters
   *         (production [2a]) are included, as they are allowed as character references.
   */
  public static boolean isXml11Char (final int nCodePoint)
  {
    if (nCodePoint < 0xD800)
      return nCodePoint > 0;
    if (nCodePoint < 0xE000)
      return false;
    if (nCodePoint < 0x10000)
      return nCodePoint != 0xFFFE && nCodePoint != 0xFFFF;
    return nCodePoint <= 0x10FFFF;
  }

  /**
   * @param c
   *        The character to check
   * @return <code>true</code> if it is a public ID character (production [13]).
   */
  public static boolean isPubidChar (final int c)
  {
    return c < 128 && (ASCII_FLAGS[c] & F_PUBID) != 0;
  }

  /**
   * Checks a string against the production Name (colons allowed) under the given name rules.
   *
   * @param s
   *        The string to check. May be <code>null</code>.
   * @param eRules
   *        The name rules to apply. May not be <code>null</code>.
   * @return <code>true</code> if it is a name.
   */
  public static boolean isName (@Nullable final String s, @NonNull final EXmlNameRules eRules)
  {
    if (s == null || s.isEmpty ())
      return false;
    final int nLen = s.length ();
    int i = 0;
    while (i < nLen)
    {
      final int cp = s.codePointAt (i);
      // a lone surrogate (a valid pair is one supplementary code point)
      if (cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE)
        return false;
      if (i == 0 ? !isNameStartCodePoint (cp, eRules) : !isNameCodePoint (cp, eRules))
        return false;
      i += Character.charCount (cp);
    }
    return true;
  }

  /**
   * Checks a string against the production NCName (a name without colon) under the given name
   * rules.
   *
   * @param s
   *        The string to check. May be <code>null</code>.
   * @param eRules
   *        The name rules to apply. May not be <code>null</code>.
   * @return <code>true</code> if it is an NCName.
   */
  public static boolean isNCName (@Nullable final String s, @NonNull final EXmlNameRules eRules)
  {
    return isName (s, eRules) && s.indexOf (':') < 0;
  }

  /**
   * Checks a string against the production Nmtoken under the given name rules.
   *
   * @param s
   *        The string to check. May be <code>null</code>.
   * @param eRules
   *        The name rules to apply. May not be <code>null</code>.
   * @return <code>true</code> if it is a name token.
   */
  public static boolean isNmtoken (@Nullable final String s, @NonNull final EXmlNameRules eRules)
  {
    if (s == null || s.isEmpty ())
      return false;
    final int nLen = s.length ();
    int i = 0;
    while (i < nLen)
    {
      final int cp = s.codePointAt (i);
      if ((cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE) || !isNameCodePoint (cp, eRules))
        return false;
      i += Character.charCount (cp);
    }
    return true;
  }

  /**
   * Checks a string against the production QName of Namespaces in XML: either an NCName or two
   * NCNames separated by one colon, under the given name rules.
   *
   * @param s
   *        The string to check. May be <code>null</code>.
   * @param eRules
   *        The name rules to apply. May not be <code>null</code>.
   * @return <code>true</code> if it is a qualified name.
   */
  public static boolean isQName (@Nullable final String s, @NonNull final EXmlNameRules eRules)
  {
    if (!isName (s, eRules))
      return false;
    final int nColon = s.indexOf (':');
    if (nColon < 0)
      return true;
    if (nColon == 0 || nColon == s.length () - 1 || s.indexOf (':', nColon + 1) >= 0)
      return false;
    // the local part must start with a name start character
    return isNameStartCodePoint (s.codePointAt (nColon + 1), eRules);
  }

  /**
   * @param s
   *        The string to check
   * @return <code>true</code> if it consists of white space only (also when empty)
   */
  public static boolean isAllWS (@NonNull final String s)
  {
    for (int i = 0; i < s.length (); i++)
      if (!isWS (s.charAt (i)))
        return false;
    return true;
  }

  /**
   * @param aBuf
   *        The buffer
   * @param nOfs
   *        The start offset
   * @param nLen
   *        The number of characters
   * @return <code>true</code> if the characters are white space only (also when empty)
   */
  public static boolean isAllWS (final char @NonNull [] aBuf, final int nOfs, final int nLen)
  {
    final int nEnd = nOfs + nLen;
    for (int i = nOfs; i < nEnd; i++)
    {
      final char c = aBuf[i];
      if (c > 0x20 || (c != 0x20 && c != 0x0A && c != 0x09 && c != 0x0D))
        return false;
    }
    return true;
  }
}
