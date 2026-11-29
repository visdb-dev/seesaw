/* *****************************************************************************
 * Portions created by Ernie Rael are
 * Copyright (C) 2026 Ernie Rael.  All Rights Reserved.
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org.
 *
 * Contributor(s): Ernie Rael <errael@raelity.com>
 * ****************************************************************************/
package dev.visdb.seesaw.decorators;

import java.awt.Component;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;

import dev.visdb.seesaw.utils.SsComponent;
import dev.visdb.seesaw.utils.SsUtils;


import static dev.visdb.seesaw.utils.JStuff.sf;

/**
 * Base class for a {@link Decorator}.
 * <p>
 * Decorating does nothing until the component is inside a decorator panel,
 * see {@link SsUtils#createDecoratorPanel(java.awt.Component)}; so
 * the component is also decorated when it, or a panel holding it, is
 * added to a decorator panel. A component bound, and so decorated,
 * before then would otherwise show no error until the next decorate.
 */
public abstract class BaseDecorator extends BaseAnyDecorator implements Decorator {
  private HierarchyListener hierarchyListener;

  /** {@inheritDoc} */
  @Override
  public void install(SsComponent comp) {
    super.install(comp);
    hierarchyListener = (e) -> {
      if ((e.getChangeFlags() & HierarchyEvent.PARENT_CHANGED) != 0
          && SsUtils.findDecoratorPanel((Component)comp) != null)
        decorate();
    };
    ((Component)comp).addHierarchyListener(hierarchyListener);
  }

  /** {@inheritDoc} */
  @Override
  public void uninstall() {
    if (hierarchyListener != null) {
      ((Component)getSsComponent()).removeHierarchyListener(hierarchyListener);
      hierarchyListener = null;
    }
    super.uninstall();
  }

  /**
   * {@inheritDoc }
   */
  @Override
  public String toString() {
    return sf("Decorator{%s}", getDecoratorStyle());
  }
}
// vi: sw=2 ts=8
