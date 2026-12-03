/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
//! A Zombie Camera shot is staged before the shutter and saved only when the
//! guest reaches its successful capture callback.

use crate::gles::{gles11_raw as gl, GLES};
use std::io;
use std::path::{Path, PathBuf};

struct Frame {
    width: u32,
    height: u32,
    rgba: Vec<u8>,
}

#[derive(Default)]
pub struct Capture {
    requested: bool,
    frame: Option<io::Result<Frame>>,
}

impl Capture {
    pub fn request(&mut self) {
        self.requested = true;
        self.frame = None;
    }

    /// Called immediately after the final rotated quad is drawn and before
    /// swap. Only one viewport is read per shutter, without the letterboxing.
    pub fn read_frame(&mut self, gles: &mut dyn GLES, viewport: (u32, u32, u32, u32)) {
        if std::mem::take(&mut self.requested) {
            self.frame = Some(Frame::read(gles, viewport));
        }
    }

    pub fn save(&mut self) -> io::Result<PathBuf> {
        let frame = std::mem::take(self)
            .frame
            .ok_or_else(|| io::Error::other("no presented game frame"))??;
        #[cfg(windows)]
        let dir = dirs::picture_dir()
            .ok_or_else(|| io::Error::other("Windows Pictures folder is unavailable"))?
            .join("ZombieFarm");
        #[cfg(not(windows))]
        let dir = crate::paths::user_data_base_path().join("ZombieFarmPhotos");
        frame.write_png(&dir)
    }
}

impl Frame {
    fn read(gles: &mut dyn GLES, (x, y, width, height): (u32, u32, u32, u32)) -> io::Result<Self> {
        let size = (width as usize)
            .checked_mul(height as usize)
            .and_then(|n| n.checked_mul(4))
            .filter(|&n| n > 0 && n <= 256 * 1024 * 1024)
            .ok_or_else(|| io::Error::other("invalid camera viewport size"))?;
        let mut rgba = Vec::new();
        rgba.try_reserve_exact(size).map_err(io::Error::other)?;
        rgba.resize(size, 0u8);
        unsafe {
            // RGBA rows occupy a multiple of 4 bytes, but the guest can
            // choose PACK_ALIGNMENT = 8. Restore it after reading.
            let mut alignment = 4;
            gles.GetIntegerv(gl::PACK_ALIGNMENT, &mut alignment);
            gles.PixelStorei(gl::PACK_ALIGNMENT, 4);
            gles.ReadPixels(
                x as _,
                y as _,
                width as _,
                height as _,
                gl::RGBA,
                gl::UNSIGNED_BYTE,
                rgba.as_mut_ptr().cast(),
            );
            gles.PixelStorei(gl::PACK_ALIGNMENT, alignment);
        }
        // The opaque displayed farm has many colors. Reject a failed read or
        // a blank shutter frame instead of writing an empty picture.
        if rgba.chunks_exact(4).all(|p| p[..3] == rgba[..3]) {
            return Err(io::Error::other("game camera returned a blank frame"));
        }
        Ok(Self {
            width,
            height,
            rgba,
        })
    }

    fn write_png(self, dir: &Path) -> io::Result<PathBuf> {
        std::fs::create_dir_all(dir)?;
        let mut tmp = tempfile::NamedTempFile::new_in(dir)?;
        {
            let mut encoder = png::Encoder::new(tmp.as_file_mut(), self.width, self.height);
            encoder.set_color(png::ColorType::Rgb);
            encoder.set_depth(png::BitDepth::Eight);
            encoder.set_compression(png::Compression::Fast);
            let mut writer = encoder.write_header()?;
            let mut stream = writer.stream_writer()?;
            // GL starts at the bottom left. Preserve the displayed RGB,
            // ignoring the window framebuffer's unused alpha channel.
            let width = self.width as usize;
            let mut row = vec![0; width * 3];
            for gl_row in self.rgba.chunks_exact(width * 4).rev() {
                for (dst, src) in row.chunks_exact_mut(3).zip(gl_row.chunks_exact(4)) {
                    dst.copy_from_slice(&src[..3]);
                }
                std::io::Write::write_all(&mut stream, &row)?;
            }
            stream.finish()?;
            writer.finish()?;
        }
        let stamp = chrono::Local::now().format("%Y%m%d-%H%M%S-%3f").to_string();
        // The random name of the staging file also disambiguates concurrent
        // captures and system clock changes. Never replace a previous photo.
        let nonce = tmp.path().file_name().unwrap().to_string_lossy();
        let path = dir.join(format!(
            "ZombieFarm-{stamp}-{}.png",
            nonce.trim_start_matches('.')
        ));
        tmp.persist_noclobber(&path).map_err(|e| {
            io::Error::new(
                e.error.kind(),
                format!("could not publish camera PNG: {}", e.error),
            )
        })?;
        Ok(path)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn saved_photo_is_upright_opaque_and_never_overwrites() {
        let dir = tempfile::tempdir().unwrap();
        let frame = || Frame {
            width: 2,
            height: 2,
            rgba: vec![0, 0, 255, 0, 255, 255, 255, 0, 255, 0, 0, 0, 0, 255, 0, 0],
        };
        let first = frame().write_png(dir.path()).unwrap();
        let second = frame().write_png(dir.path()).unwrap();
        assert_ne!(first, second);
        assert_eq!(dir.path().read_dir().unwrap().count(), 2);
        let image = crate::image::Image::from_bytes(&std::fs::read(first).unwrap()).unwrap();
        assert_eq!(image.dimensions(), (2, 2));
        assert_eq!(
            image.pixels(),
            &[255, 0, 0, 255, 0, 255, 0, 255, 0, 0, 255, 255, 255, 255, 255, 255]
        );
    }
}
