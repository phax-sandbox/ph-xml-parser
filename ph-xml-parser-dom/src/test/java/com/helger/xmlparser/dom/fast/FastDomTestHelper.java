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
package com.helger.xmlparser.dom.fast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.DOMException;
import org.xml.sax.InputSource;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.xmlparser.dom.DomBuildOptions;
import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.XmlParserSettings;
import com.helger.xmlparser.parser.XmlScanner;

/**
 * Helpers for the fast DOM tests.
 *
 * @author Philip Helger
 */
@Immutable
final class FastDomTestHelper
{
  private FastDomTestHelper ()
  {}

  @NonNull
  static XmlScanner createScanner (@NonNull final String sXml, final boolean bNamespaceAware) throws Exception
  {
    final XmlParserSettings aSettings = new XmlParserSettings ().setNamespaceAware (bNamespaceAware)
                                                                .setReportNamespaceAttributes (true)
                                                                .setXmlnsURIs (true)
                                                                .setKeepInternalSubset (true)
                                                                .setReportEntityBoundaries (true)
                                                                .setReportCDataBoundaries (true);
    final XmlScanner aScanner = new XmlScanner (aSettings, new SymbolTable (64, 1024));
    aScanner.setInput (new InputSource (new NonBlockingStringReader (sXml)));
    return aScanner;
  }

  @NonNull
  static FastDocument parse (@NonNull final String sXml, @NonNull final DomBuildOptions aOptions) throws Exception
  {
    final XmlScanner aScanner = createScanner (sXml, aOptions.isNamespaceAware ());
    try
    {
      return new FastDomBuilder (aOptions).build (aScanner, null);
    }
    finally
    {
      aScanner.reset ();
    }
  }

  @NonNull
  static FastDocument parse (@NonNull final String sXml) throws Exception
  {
    return parse (sXml, new DomBuildOptions ().setNamespaceAware (true));
  }

  @FunctionalInterface
  interface IThrowingRunnable
  {
    void run () throws Exception;
  }

  static void assertDOMException (final short nCode, @NonNull final IThrowingRunnable aRunnable)
  {
    try
    {
      aRunnable.run ();
      fail ("Expected DOMException with code " + nCode);
    }
    catch (final DOMException ex)
    {
      assertEquals ("Wrong DOMException code: " + ex.getMessage (), nCode, ex.code);
    }
    catch (final Exception ex)
    {
      throw new IllegalStateException ("Unexpected exception", ex);
    }
  }
}
