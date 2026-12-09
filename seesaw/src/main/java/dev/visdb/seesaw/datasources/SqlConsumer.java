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
package dev.visdb.seesaw.datasources;

import java.sql.SQLException;

/**
 * Like {@link java.util.function.Consumer}, but {@code accept} may throw
 * SQLException.
 * @param <T> the type of the input
 */
@FunctionalInterface
public interface SqlConsumer<T> {
  /**
   * Perform the operation.
   * @param t the input
   * @throws SQLException
   */
  void accept(T t) throws SQLException;
}
// vi: sw=2 ts=8
