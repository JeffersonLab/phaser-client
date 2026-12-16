package org.jlab.phaser.swing.table;

import static org.junit.Assert.assertEquals;

import java.util.Date;
import java.util.List;
import org.jlab.phaser.model.Algorithm;
import org.jlab.phaser.model.JobRecord;
import org.junit.Test;

public class JobTableModelTest {
  @Test
  public void historyShowsAlgorithmAndOnlyApplicableLimits() {
    JobTableModel table = new JobTableModel("yyyy-MM-dd");
    table.setJobs(List.of(record(Algorithm.SKI), record(Algorithm.KREST)));
    assertEquals("SKI", table.getValueAt(0, table.findColumn("Algorithm")));
    assertEquals("KREST", table.getValueAt(1, table.findColumn("Algorithm")));
    assertEquals("10", table.getValueAt(0, 3));
    assertEquals("N/A", table.getValueAt(1, 3));
    assertEquals("N/A", table.getValueAt(1, 4));
    assertEquals("8", table.getValueAt(1, table.findColumn("# Results")));
  }

  private JobRecord record(Algorithm algorithm) {
    return new JobRecord(1, new Date(), null, false, false, 10, 0.001f, algorithm, 4, 8);
  }
}
