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

import java.util.Locale;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonnegative;

/**
 * The two flavours of the parser. They read exactly the same language and report the same events;
 * they differ in how they trade memory for speed.
 *
 * @author Philip Helger
 */
public enum EParserFlavour
{
  /**
   * Optimised for throughput: large input buffers (64K characters), a large symbol table that is
   * kept between parses, and (for DOM) a fully mutable object tree.
   */
  FAST (64 * 1024, 64 * 1024, 1024, 16 * 1024),
  /**
   * Optimised for memory: small input buffers (4K characters) that only grow for single tokens
   * larger than that, a small symbol table that is dropped between parses when it grew, and (for
   * DOM) a read-only array based tree.
   */
  COMPACT (4 * 1024, 4 * 1024, 128, 1024);

  private final int m_nCharBufferSize;
  private final int m_nByteBufferSize;
  private final int m_nSymbolTableCapacity;
  private final int m_nSymbolTableRetained;

  EParserFlavour (@Nonnegative final int nCharBufferSize,
                  @Nonnegative final int nByteBufferSize,
                  @Nonnegative final int nSymbolTableCapacity,
                  @Nonnegative final int nSymbolTableRetained)
  {
    m_nCharBufferSize = nCharBufferSize;
    m_nByteBufferSize = nByteBufferSize;
    m_nSymbolTableCapacity = nSymbolTableCapacity;
    m_nSymbolTableRetained = nSymbolTableRetained;
  }

  /**
   * @return The initial size of the character buffer of the document entity.
   */
  @Nonnegative
  public int getCharBufferSize ()
  {
    return m_nCharBufferSize;
  }

  /**
   * @return The size of the byte buffer of a decoder.
   */
  @Nonnegative
  public int getByteBufferSize ()
  {
    return m_nByteBufferSize;
  }

  /**
   * @return The initial capacity of the symbol table.
   */
  @Nonnegative
  public int getSymbolTableCapacity ()
  {
    return m_nSymbolTableCapacity;
  }

  /**
   * @return The number of names up to which the symbol table is kept between parses.
   */
  @Nonnegative
  public int getSymbolTableRetained ()
  {
    return m_nSymbolTableRetained;
  }

  /**
   * @return The flavour's name in lower case, for messages
   */
  @NonNull
  public String getDisplayName ()
  {
    return name ().toLowerCase (Locale.ROOT);
  }
}
