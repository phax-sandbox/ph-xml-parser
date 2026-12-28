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
package com.helger.xmlparser.sax;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.ext.Attributes2;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingStringReader;

/**
 * Tests of {@link ScannerAttributes}, the {@link Attributes2} implementation of the SAX reader.
 *
 * @author Philip Helger
 */
public final class ScannerAttributesTest
{
  @FunctionalInterface
  private interface IAttributesCheck
  {
    void check (@NonNull String sQName, @NonNull Attributes2 aAttrs) throws Exception;
  }

  private static void _parse (@NonNull final String sXml, final boolean bNamespaces, @NonNull final IAttributesCheck aCheck) throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setFeature ("http://xml.org/sax/features/namespaces", bNamespaces);
    final List <String> aSeen = new ArrayList <> ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        try
        {
          aCheck.check (sQName, (Attributes2) aAttrs);
        }
        catch (final RuntimeException ex)
        {
          throw ex;
        }
        catch (final Exception ex)
        {
          throw new IllegalStateException (ex);
        }
        aSeen.add (sQName);
      }
    });
    aReader.parse (new InputSource (new NonBlockingStringReader (sXml)));
    assertFalse (aSeen.isEmpty ());
  }

  @Test
  public void testByIndexAndName () throws Exception
  {
    _parse ("<!DOCTYPE a [<!ATTLIST a d CDATA 'def'>]><a x='1' p:y='2' xmlns:p='urn:p'/>", true, (sQName, aAttrs) -> {
      // the namespace declaration is not reported (namespace-prefixes is off)
      assertEquals (3, aAttrs.getLength ());
      assertEquals ("x", aAttrs.getQName (0));
      assertEquals ("p:y", aAttrs.getQName (1));
      assertEquals ("d", aAttrs.getQName (2));

      assertEquals (0, aAttrs.getIndex ("x"));
      assertEquals (1, aAttrs.getIndex ("p:y"));
      assertEquals (2, aAttrs.getIndex ("d"));
      assertEquals (-1, aAttrs.getIndex ("y"));
      assertEquals (-1, aAttrs.getIndex ("xmlns:p"));
      assertEquals (-1, aAttrs.getIndex ((String) null));
      assertEquals ("2", aAttrs.getValue ("p:y"));
      assertEquals ("def", aAttrs.getValue ("d"));
      assertNull (aAttrs.getValue ("nope"));

      assertEquals ("", aAttrs.getURI (0));
      assertEquals ("urn:p", aAttrs.getURI (1));
      assertEquals ("y", aAttrs.getLocalName (1));
      assertEquals (0, aAttrs.getIndex ("", "x"));
      assertEquals (1, aAttrs.getIndex ("urn:p", "y"));
      assertEquals (2, aAttrs.getIndex ("", "d"));
      assertEquals (-1, aAttrs.getIndex ("", "y"));
      assertEquals (-1, aAttrs.getIndex ("urn:p", "x"));
      assertEquals (-1, aAttrs.getIndex (null, "x"));
      assertEquals (-1, aAttrs.getIndex ("", null));
      assertEquals ("2", aAttrs.getValue ("urn:p", "y"));
      assertNull (aAttrs.getValue ("urn:other", "y"));
      for (int i = 0; i < aAttrs.getLength (); i++)
      {
        assertEquals (i, aAttrs.getIndex (aAttrs.getQName (i)));
        assertEquals (i, aAttrs.getIndex (aAttrs.getURI (i), aAttrs.getLocalName (i)));
      }

      // invalid indices give null
      for (final int nIndex : new int [] { -1, 3, 100 })
      {
        assertNull (aAttrs.getURI (nIndex));
        assertNull (aAttrs.getLocalName (nIndex));
        assertNull (aAttrs.getQName (nIndex));
        assertNull (aAttrs.getType (nIndex));
        assertNull (aAttrs.getValue (nIndex));
      }
    });
  }

  @Test
  public void testTypes () throws Exception
  {
    final String sXml = "<!DOCTYPE a [<!NOTATION n SYSTEM 'n'><!ENTITY u SYSTEM 'u' NDATA n>" +
                        "<!ATTLIST a c CDATA #IMPLIED i ID #IMPLIED r IDREF #IMPLIED rs IDREFS #IMPLIED e ENTITY #IMPLIED es ENTITIES #IMPLIED" +
                        " t NMTOKEN #IMPLIED ts NMTOKENS #IMPLIED n NOTATION (n) #IMPLIED en (p|q) #IMPLIED>]>" +
                        "<a c='1' i='x' r='x' rs='x' e='u' es='u' t='t' ts='t' n='n' en='p' und='z'/>";
    _parse (sXml, true, (sQName, aAttrs) -> {
      final String [] [] aExpected = { { "c", "CDATA" },
                                       { "i", "ID" },
                                       { "r", "IDREF" },
                                       { "rs", "IDREFS" },
                                       { "e", "ENTITY" },
                                       { "es", "ENTITIES" },
                                       { "t", "NMTOKEN" },
                                       { "ts", "NMTOKENS" },
                                       { "n", "NOTATION" },
                                       // enumerations are reported as NMTOKEN
                                       { "en", "NMTOKEN" },
                                       // undeclared attributes are CDATA
                                       { "und", "CDATA" } };
      assertEquals (aExpected.length, aAttrs.getLength ());
      for (int i = 0; i < aExpected.length; i++)
      {
        assertEquals (aExpected[i][0], aAttrs.getQName (i));
        assertEquals (aExpected[i][0], aExpected[i][1], aAttrs.getType (i));
        assertEquals (aExpected[i][0], aExpected[i][1], aAttrs.getType (aExpected[i][0]));
        assertEquals (aExpected[i][0], aExpected[i][1], aAttrs.getType ("", aExpected[i][0]));
      }
      assertNull (aAttrs.getType ("nope"));
      assertNull (aAttrs.getType ("urn:x", "c"));
    });
  }

  @Test
  public void testDeclaredAndSpecified () throws Exception
  {
    _parse ("<!DOCTYPE a [<!ATTLIST a s CDATA #IMPLIED d CDATA 'def' f CDATA #FIXED 'fix'>]><a s='1' u='2' f='fix'/>", true, (sQName, aAttrs) -> {
      assertEquals (4, aAttrs.getLength ());
      // s, u, f specified; d defaulted
      assertEquals ("s", aAttrs.getQName (0));
      assertEquals ("u", aAttrs.getQName (1));
      assertEquals ("f", aAttrs.getQName (2));
      assertEquals ("d", aAttrs.getQName (3));
      assertTrue (aAttrs.isDeclared (0));
      assertFalse (aAttrs.isDeclared (1));
      assertTrue (aAttrs.isDeclared (2));
      assertTrue (aAttrs.isDeclared (3));
      assertTrue (aAttrs.isSpecified (0));
      assertTrue (aAttrs.isSpecified (1));
      assertTrue (aAttrs.isSpecified (2));
      assertFalse (aAttrs.isSpecified (3));

      assertTrue (aAttrs.isDeclared ("s"));
      assertFalse (aAttrs.isDeclared ("u"));
      assertTrue (aAttrs.isDeclared ("", "d"));
      assertFalse (aAttrs.isDeclared ("", "u"));
      assertTrue (aAttrs.isSpecified ("f"));
      assertFalse (aAttrs.isSpecified ("d"));
      assertTrue (aAttrs.isSpecified ("", "u"));
      assertFalse (aAttrs.isSpecified ("", "d"));

      // Attributes2: an invalid index gives ArrayIndexOutOfBoundsException, an unknown name
      // IllegalArgumentException
      for (final int nIndex : new int [] { -1, 4 })
      {
        try
        {
          aAttrs.isDeclared (nIndex);
          fail ();
        }
        catch (final ArrayIndexOutOfBoundsException ex)
        {
          // expected
        }
        try
        {
          aAttrs.isSpecified (nIndex);
          fail ();
        }
        catch (final ArrayIndexOutOfBoundsException ex)
        {
          // expected
        }
      }
      try
      {
        aAttrs.isDeclared ("nope");
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
      try
      {
        aAttrs.isDeclared ("urn:x", "s");
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
      try
      {
        aAttrs.isSpecified ("nope");
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
      try
      {
        aAttrs.isSpecified ("", "nope");
        fail ();
      }
      catch (final IllegalArgumentException ex)
      {
        // expected
      }
    });
  }

  @Test
  public void testNoAttributes () throws Exception
  {
    _parse ("<a/>", true, (sQName, aAttrs) -> {
      assertEquals (0, aAttrs.getLength ());
      assertEquals (-1, aAttrs.getIndex ("a"));
      assertNull (aAttrs.getValue (0));
    });
  }

  @Test
  public void testDefaultedNamespaceDeclaration () throws Exception
  {
    // a namespace declaration defaulted from the DTD binds the prefix
    final List <String> aOut = new ArrayList <> ();
    final PhXmlXMLReader aReader = new PhXmlXMLReader ();
    aReader.setContentHandler (new DefaultHandler2 ()
    {
      @Override
      public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttrs)
      {
        aOut.add ("{" + sURI + "}" + sLocalName);
        for (int i = 0; i < aAttrs.getLength (); i++)
          aOut.add ("@{" + aAttrs.getURI (i) + "}" + aAttrs.getLocalName (i) + "=" + aAttrs.getValue (i));
      }
    });
    aReader.parse (new InputSource (new NonBlockingStringReader ("<!DOCTYPE p:a [<!ATTLIST p:a xmlns:p CDATA #FIXED 'urn:p' p:d CDATA 'v'>]><p:a/>")));
    assertEquals ("[{urn:p}a, @{urn:p}d=v]", aOut.toString ());
  }

  @Test
  public void testWithoutNamespaces () throws Exception
  {
    _parse ("<a p:x='1' y='2' xmlns:p='urn:p'/>", false, (sQName, aAttrs) -> {
      // namespace declarations are normal attributes; like the JDK, the local name is the
      // qualified name and there is no URI
      assertEquals (3, aAttrs.getLength ());
      for (int i = 0; i < aAttrs.getLength (); i++)
      {
        assertEquals ("", aAttrs.getURI (i));
        assertEquals (aAttrs.getQName (i), aAttrs.getLocalName (i));
        assertEquals (i, aAttrs.getIndex (aAttrs.getQName (i)));
      }
      assertEquals ("1", aAttrs.getValue ("p:x"));
      assertEquals ("urn:p", aAttrs.getValue ("xmlns:p"));
      assertEquals (1, aAttrs.getIndex ("", "y"));
    });
  }

  @Test
  public void testIndexByURIAndLocalNameWithoutNamespaces () throws Exception
  {
    _parse ("<a p:x='1' y='2' xmlns:p='urn:p'/>", false, (sQName, aAttrs) -> {
      // getIndex(getURI(i), getLocalName(i)) must find the attribute again, as with the JDK parser
      for (int i = 0; i < aAttrs.getLength (); i++)
        assertEquals (aAttrs.getQName (i), i, aAttrs.getIndex (aAttrs.getURI (i), aAttrs.getLocalName (i)));
      assertEquals ("1", aAttrs.getValue ("", "p:x"));
      // the part after the colon is no local name without namespace processing
      assertEquals (-1, aAttrs.getIndex ("", "x"));
    });
  }
}
