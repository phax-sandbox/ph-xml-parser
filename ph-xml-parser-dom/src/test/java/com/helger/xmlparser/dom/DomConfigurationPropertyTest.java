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
package com.helger.xmlparser.dom;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import org.w3c.dom.DOMConfiguration;
import org.w3c.dom.DOMErrorHandler;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Property test of the {@link DOMConfiguration} of both flavours against a model of DOM Level 3
 * Core (section 1.4, "DOMConfiguration"): parameter names are case-insensitive, an unknown name is
 * NOT_FOUND_ERR, a value of the wrong type TYPE_MISMATCH_ERR, an unsupported value
 * NOT_SUPPORTED_ERR, <code>canSetParameter</code> answers whether <code>setParameter</code> would
 * succeed, <code>null</code> resets a parameter, and "infoset" sets and reports its group.
 *
 * @author Philip Helger
 */
public final class DomConfigurationPropertyTest
{
  private static final List <String> BOOLEAN_PARAMETERS = List.of ("canonical-form",
                                                                   "cdata-sections",
                                                                   "check-character-normalization",
                                                                   "comments",
                                                                   "datatype-normalization",
                                                                   "element-content-whitespace",
                                                                   "entities",
                                                                   "infoset",
                                                                   "namespaces",
                                                                   "namespace-declarations",
                                                                   "normalize-characters",
                                                                   "split-cdata-sections",
                                                                   "validate",
                                                                   "validate-if-schema",
                                                                   "well-formed");
  /** Section 1.4: the parameters whose value true is required */
  private static final List <String> REQUIRED_TRUE = List.of ("cdata-sections",
                                                              "comments",
                                                              "element-content-whitespace",
                                                              "entities",
                                                              "namespaces",
                                                              "namespace-declarations",
                                                              "split-cdata-sections",
                                                              "well-formed");
  /** The parameters ph-xml-parser supports only with their default value false */
  private static final List <String> ONLY_FALSE = List.of ("canonical-form",
                                                           "check-character-normalization",
                                                           "datatype-normalization",
                                                           "normalize-characters",
                                                           "validate",
                                                           "validate-if-schema");
  /** "infoset" true forces these to false */
  private static final List <String> INFOSET_FALSE = List.of ("validate-if-schema",
                                                              "entities",
                                                              "datatype-normalization",
                                                              "cdata-sections");
  /** "infoset" true forces these to true */
  private static final List <String> INFOSET_TRUE = List.of ("namespace-declarations",
                                                             "well-formed",
                                                             "element-content-whitespace",
                                                             "comments",
                                                             "namespaces");
  private static final DOMErrorHandler HANDLER = e -> true;
  private static final Object [] VALUES = { Boolean.TRUE, Boolean.FALSE, null, "true", HANDLER };

  /** The model: the expected value of every parameter */
  private static final class Model
  {
    private final Map <String, Object> m_aValues = new LinkedHashMap <> ();
    private final boolean m_bFixed;

    Model (final boolean bFixed)
    {
      m_bFixed = bFixed;
      for (final String sName : BOOLEAN_PARAMETERS)
        if (!sName.equals ("infoset"))
          m_aValues.put (sName, Boolean.valueOf (REQUIRED_TRUE.contains (sName)));
      m_aValues.put ("error-handler", null);
    }

    @Nullable
    Object get (@NonNull final String sName)
    {
      if (sName.equals ("infoset"))
      {
        for (final String s : INFOSET_FALSE)
          if (Boolean.TRUE.equals (m_aValues.get (s)))
            return Boolean.FALSE;
        for (final String s : INFOSET_TRUE)
          if (Boolean.FALSE.equals (m_aValues.get (s)))
            return Boolean.FALSE;
        return Boolean.TRUE;
      }
      return m_aValues.get (sName);
    }

    /**
     * @return <code>null</code> if setting succeeds, the expected DOMException code otherwise
     */
    @Nullable
    Short set (@NonNull final String sName, @Nullable final Object aValue, final boolean bApply)
    {
      final boolean bKnown = m_aValues.containsKey (sName) || sName.equals ("infoset");
      if (!bKnown)
        return Short.valueOf (DOMException.NOT_FOUND_ERR);
      if (m_bFixed)
        return Short.valueOf (DOMException.NOT_SUPPORTED_ERR);
      if (sName.equals ("error-handler"))
      {
        if (aValue != null && !(aValue instanceof DOMErrorHandler))
          return Short.valueOf (DOMException.TYPE_MISMATCH_ERR);
        if (bApply)
          m_aValues.put (sName, aValue);
        return null;
      }
      if (aValue != null && !(aValue instanceof Boolean))
        return Short.valueOf (DOMException.TYPE_MISMATCH_ERR);
      // null resets to the default
      final boolean bValue = aValue == null ? REQUIRED_TRUE.contains (sName) : ((Boolean) aValue).booleanValue ();
      if (bValue && ONLY_FALSE.contains (sName))
        return Short.valueOf (DOMException.NOT_SUPPORTED_ERR);
      if (bApply)
      {
        if (sName.equals ("infoset"))
        {
          // "Setting infoset to false has no effect"
          if (bValue)
          {
            for (final String s : INFOSET_FALSE)
              m_aValues.put (s, Boolean.FALSE);
            for (final String s : INFOSET_TRUE)
              m_aValues.put (s, Boolean.TRUE);
          }
        }
        else
          m_aValues.put (sName, Boolean.valueOf (bValue));
      }
      return null;
    }
  }

  @NonNull
  private static DOMConfiguration _createConfig (@NonNull final EParserFlavour eFlavour) throws Exception
  {
    final Document aDoc = new PhXmlDocumentBuilderFactory (eFlavour).newDocumentBuilder ()
                                                                   .parse (new InputSource (new NonBlockingStringReader ("<a/>")));
    return aDoc.getDomConfig ();
  }

  @NonNull
  private static String _randomCase (@NonNull final String sName, final int nCase)
  {
    return switch (nCase % 3)
    {
      case 0 -> sName;
      case 1 -> sName.toUpperCase (Locale.ROOT);
      default -> Character.toUpperCase (sName.charAt (0)) + sName.substring (1);
    };
  }

  @Nullable
  private static Short _set (@NonNull final DOMConfiguration aConfig, @NonNull final String sName, @Nullable final Object aValue)
  {
    try
    {
      aConfig.setParameter (sName, aValue);
      return null;
    }
    catch (final DOMException ex)
    {
      return Short.valueOf (ex.code);
    }
  }

  @Test
  public void testLikeModel ()
  {
    final List <String> aNames = new ArrayList <> (BOOLEAN_PARAMETERS);
    aNames.add ("error-handler");
    aNames.add ("unknown-parameter");
    new PropertyChecker ().forAll (Generators.of (EParserFlavour.values ()),
                                   Generators.lists (Generators.ints (0, 10_000), 0, 60),
                                   (eFlavour, aOps) -> {
                                     final DOMConfiguration aConfig = _createConfig (eFlavour);
                                     final Model aModel = new Model (eFlavour == EParserFlavour.COMPACT);
                                     final StringBuilder aLog = new StringBuilder (eFlavour.toString ());
                                     for (final Integer aOp : aOps)
                                     {
                                       final int nOp = aOp.intValue ();
                                       final String sName = aNames.get (nOp % aNames.size ());
                                       final String sCased = _randomCase (sName, nOp / aNames.size ());
                                       final Object aValue = VALUES[(nOp / aNames.size () / 3) % VALUES.length];
                                       aLog.append ("\nset ").append (sCased).append (' ').append (aValue);
                                       final Short aExpected = aModel.set (sName, aValue, false);
                                       assertEquals (aLog.toString (),
                                                     Boolean.valueOf (aExpected == null),
                                                     Boolean.valueOf (aConfig.canSetParameter (sCased, aValue)));
                                       assertEquals (aLog.toString (), aExpected, _set (aConfig, sCased, aValue));
                                       aModel.set (sName, aValue, true);
                                       for (final String sCheck : aNames)
                                         if (sCheck.equals ("unknown-parameter"))
                                         {
                                           try
                                           {
                                             aConfig.getParameter (sCheck);
                                             throw new AssertionError ("unknown parameter found");
                                           }
                                           catch (final DOMException ex)
                                           {
                                             assertEquals (DOMException.NOT_FOUND_ERR, ex.code);
                                           }
                                         }
                                         else
                                           assertEquals (aLog.toString () + "\nget " + sCheck,
                                                         aModel.get (sCheck),
                                                         aConfig.getParameter (_randomCase (sCheck, nOp)));
                                     }
                                   });
  }

  @Test
  public void testParameterNames () throws Exception
  {
    for (final EParserFlavour eFlavour : EParserFlavour.values ())
    {
      final DOMConfiguration aConfig = _createConfig (eFlavour);
      final List <String> aExpected = new ArrayList <> (BOOLEAN_PARAMETERS);
      aExpected.add ("error-handler");
      assertEquals (aExpected.size (), aConfig.getParameterNames ().getLength ());
      for (final String sName : aExpected)
        assertTrue (sName, aConfig.getParameterNames ().contains (sName));
      assertFalse (aConfig.getParameterNames ().contains ("unknown-parameter"));
      assertFalse (aConfig.canSetParameter (null, Boolean.TRUE));
      assertNull (aConfig.getParameter ("error-handler"));
    }
  }
}
