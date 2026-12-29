package com.stagepost.server.web;

import java.io.IOException;

import com.stagepost.server.instance.RecordSettings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * Stops reading an API request that is much larger than any allowed record, before it fills the memory.
 * The exact limit of a record is checked later.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class BodyLimitFilter extends OncePerRequestFilter {

	private final long maxBytes;

	/** Room for data, previousData and the rest, also when they are written with spaces. */
	BodyLimitFilter(RecordSettings settings) {
		this.maxBytes = 4 * settings.maxSize().toBytes();
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		// Decoded, because /%61pi/ is the same address
		return !UrlPathHelper.defaultInstance.getPathWithinApplication(request).startsWith("/api/");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		chain.doFilter(new HttpServletRequestWrapper(request) {

			@Override
			public ServletInputStream getInputStream() throws IOException {
				return new LimitedStream(super.getInputStream(), maxBytes);
			}

		}, response);
	}

	/** Reading went over the limit. */
	static class BodyTooLargeException extends IOException {
	}

	private static class LimitedStream extends ServletInputStream {

		private final ServletInputStream stream;

		private long left;

		LimitedStream(ServletInputStream stream, long left) {
			this.stream = stream;
			this.left = left;
		}

		@Override
		public int read() throws IOException {
			int read = stream.read();
			count(read < 0 ? 0 : 1);
			return read;
		}

		@Override
		public int read(byte[] target, int offset, int length) throws IOException {
			int read = stream.read(target, offset, length);
			count(read);
			return read;
		}

		private void count(int read) throws IOException {
			left -= Math.max(read, 0);
			if (left < 0) {
				throw new BodyTooLargeException();
			}
		}

		@Override
		public boolean isFinished() {
			return stream.isFinished();
		}

		@Override
		public boolean isReady() {
			return stream.isReady();
		}

		@Override
		public void setReadListener(ReadListener listener) {
			stream.setReadListener(listener);
		}

	}

}
