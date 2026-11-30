package io.github.arthursouto.prumo.application.port.in.result;

/**
 * What a run of the conversion of already stored evidences did.
 *
 * @param checked    how many evidences were looked at
 * @param converted  how many got a lighter file
 * @param failed     how many failed; they are tried again on the next run
 * @param bytesSaved how much smaller the converted files are, in total
 */
public record StoredOptimization(int checked, int converted, int failed, long bytesSaved) {
}
